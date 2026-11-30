package com.talkcs.backend.service;

import com.talkcs.backend.dto.CalendarEventProposalResponse;
import com.talkcs.backend.dto.CalendarEventRequest;
import com.talkcs.backend.dto.CalendarEventResponse;
import com.talkcs.backend.model.*;
import com.talkcs.backend.model.CalendarEventProposal.ProposalStatus;
import com.talkcs.backend.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class CalendarService {

    /** Length of the event and proposal text columns. */
    static final int MAX_TEXT_LENGTH = 255;
    private final CalendarEventRepository calendarEventRepository;
    private final CalendarEventProposalRepository proposalRepository;
    private final CategoryRepository categoryRepository;
    private final UserRepository userRepository;

    // Date range that covers every event, used when all visible events are requested
    private static final LocalDate ALL_FROM = LocalDate.of(1970, 1, 1);
    private static final LocalDate ALL_TO = LocalDate.of(2999, 12, 31);

    public Map<String, Object> getEventsByMonth(int year, int month, Long categoryId, String email) {
        YearMonth ym = YearMonth.of(year, month);
        Map<String, Object> result = new HashMap<>();
        result.put("events", getVisibleEvents(ym.atDay(1), ym.atEndOfMonth(), categoryId, email));
        result.put("year", year);
        result.put("month", month);
        return result;
    }

    /** All events visible to the user: every public event and the user's own private events. */
    public Map<String, Object> getAllVisibleEvents(Long categoryId, String email) {
        Map<String, Object> result = new HashMap<>();
        result.put("events", getVisibleEvents(ALL_FROM, ALL_TO, categoryId, email));
        return result;
    }

    private List<CalendarEventResponse> getVisibleEvents(LocalDate start, LocalDate end, Long categoryId, String email) {
        User currentUser = userRepository.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found"));
        boolean isAdmin = "ADMIN".equals(currentUser.getRole());

        List<CalendarEvent> publicEvents = categoryId != null
            ? calendarEventRepository.findPublicByCategoryAndDateRange(categoryId, start, end)
            : calendarEventRepository.findPublicByDateRange(start, end);

        List<CalendarEvent> privateEvents = isAdmin ? List.of()
            : (categoryId != null
                ? calendarEventRepository.findPrivateByUserAndCategoryAndDateRange(currentUser.getId(), categoryId, start, end)
                : calendarEventRepository.findPrivateByUserAndDateRange(currentUser.getId(), start, end));

        return Stream.concat(publicEvents.stream(), privateEvents.stream())
            .sorted(Comparator.comparing(CalendarEvent::getStartDate))
            .map(CalendarEventResponse::from)
            .toList();
    }

    public Map<String, Object> getUpcomingEvents(Long categoryId, int limit) {
        LocalDate today = LocalDate.now();
        List<CalendarEvent> events = categoryId != null
            ? calendarEventRepository.findUpcomingPublicByCategory(categoryId, today)
            : calendarEventRepository.findUpcomingPublic(today);

        List<CalendarEventResponse> responses = events.stream()
            .limit(limit)
            .map(CalendarEventResponse::from)
            .toList();

        Map<String, Object> result = new HashMap<>();
        result.put("events", responses);
        result.put("count", responses.size());
        return result;
    }

    public CalendarEventResponse createEvent(CalendarEventRequest req, String email) {
        User createdBy = userRepository.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found"));
        boolean isPrivileged = "ADMIN".equals(createdBy.getRole()) || "PROFESSOR".equals(createdBy.getRole());

        Category category = resolveActiveCategory(req.getCategoryId());

        CalendarEvent event = CalendarEvent.builder()
            .title(req.getTitle())
            .description(req.getDescription())
            .startDate(req.getStartDate())
            .endDate(req.getEndDate())
            .category(category)
            .createdBy(createdBy)
            .eventType(EventType.valueOf(req.getEventType().toUpperCase()))
            .createdAt(LocalDateTime.now())
            .publicEvent(isPrivileged)
            .build();

        return CalendarEventResponse.from(calendarEventRepository.save(event));
    }

    public CalendarEventProposalResponse submitProposal(CalendarEventRequest req, String email) {
        User submittedBy = userRepository.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found"));

        Category category = resolveActiveCategory(req.getCategoryId());

        CalendarEventProposal proposal = CalendarEventProposal.builder()
            .title(req.getTitle())
            .description(req.getDescription())
            .startDate(req.getStartDate())
            .endDate(req.getEndDate())
            .eventType(EventType.valueOf(req.getEventType().toUpperCase()))
            .category(category)
            .submittedBy(submittedBy)
            .createdAt(LocalDateTime.now())
            .build();

        return CalendarEventProposalResponse.from(proposalRepository.save(proposal));
    }

    public List<CalendarEventProposalResponse> getPendingProposals() {
        return proposalRepository.findByStatusOrderByCreatedAtDesc(ProposalStatus.PENDING)
            .stream().map(CalendarEventProposalResponse::from).toList();
    }

    public List<CalendarEventProposalResponse> getMyProposals(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found"));
        return proposalRepository.findBySubmittedByIdOrderByCreatedAtDesc(user.getId())
            .stream().map(CalendarEventProposalResponse::from).toList();
    }

    @Transactional
    public CalendarEventResponse approveProposal(Long proposalId) {
        CalendarEventProposal proposal = proposalRepository.findById(proposalId)
            .orElseThrow(() -> new RuntimeException("Proposal not found"));
        requirePending(proposal);

        CalendarEvent event = CalendarEvent.builder()
            .title(proposal.getTitle())
            .description(proposal.getDescription())
            .startDate(proposal.getStartDate())
            .endDate(proposal.getEndDate())
            .eventType(proposal.getEventType())
            .category(proposal.getCategory())
            .createdBy(proposal.getSubmittedBy())
            .createdAt(LocalDateTime.now())
            .publicEvent(true)
            .build();

        CalendarEventResponse response = CalendarEventResponse.from(calendarEventRepository.save(event));
        proposal.setStatus(ProposalStatus.APPROVED);
        proposalRepository.save(proposal);
        return response;
    }

    public CalendarEventProposalResponse rejectProposal(Long proposalId, String adminNote) {
        CalendarEventProposal proposal = proposalRepository.findById(proposalId)
            .orElseThrow(() -> new RuntimeException("Proposal not found"));
        requirePending(proposal);
        if (adminNote != null && adminNote.length() > MAX_TEXT_LENGTH) {
            throw new RuntimeException("The note can be at most " + MAX_TEXT_LENGTH + " characters");
        }

        proposal.setStatus(ProposalStatus.REJECTED);
        proposal.setAdminNote(adminNote);
        return CalendarEventProposalResponse.from(proposalRepository.save(proposal));
    }

    public CalendarEventResponse updateEvent(Long id, CalendarEventRequest req, String email) {
        CalendarEvent event = calendarEventRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Event not found"));
        User currentUser = userRepository.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found"));

        if (!canModify(event, currentUser)) throw new RuntimeException("Unauthorized");

        event.setTitle(req.getTitle());
        event.setDescription(req.getDescription());
        event.setStartDate(req.getStartDate());
        event.setEndDate(req.getEndDate());
        event.setEventType(EventType.valueOf(req.getEventType().toUpperCase()));
        event.setCategory(resolveCategory(req.getCategoryId()));

        return CalendarEventResponse.from(calendarEventRepository.save(event));
    }

    public void deleteEvent(Long id, String email) {
        CalendarEvent event = calendarEventRepository.findById(id)
            .orElseThrow(() -> new RuntimeException("Event not found"));
        User currentUser = userRepository.findByEmail(email)
            .orElseThrow(() -> new RuntimeException("User not found"));

        if (!canModify(event, currentUser)) throw new RuntimeException("Unauthorized");

        calendarEventRepository.deleteById(id);
    }

    /**
     * Public events may be changed only by ADMIN or PROFESSOR users (including approved
     * proposals, which the submitting student no longer controls). Private events may be
     * changed only by their creator.
     */
    private boolean canModify(CalendarEvent event, User user) {
        if (event.isPublicEvent()) {
            return "ADMIN".equals(user.getRole()) || "PROFESSOR".equals(user.getRole());
        }
        return event.getCreatedBy() != null && event.getCreatedBy().getId().equals(user.getId());
    }

    private void requirePending(CalendarEventProposal proposal) {
        if (proposal.getStatus() != ProposalStatus.PENDING) {
            throw new RuntimeException("Only pending proposals can be approved or rejected");
        }
    }

    /** Resolves a category for new content; archived categories are rejected. */
    private Category resolveActiveCategory(Long categoryId) {
        Category category = resolveCategory(categoryId);
        if (category != null && category.isArchived()) {
            throw new RuntimeException("Category is archived");
        }
        return category;
    }

    private Category resolveCategory(Long categoryId) {
        if (categoryId == null) return null;
        return categoryRepository.findById(categoryId)
            .orElseThrow(() -> new RuntimeException("Category not found"));
    }
}
