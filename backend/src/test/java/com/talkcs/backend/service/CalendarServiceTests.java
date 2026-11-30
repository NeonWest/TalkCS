package com.talkcs.backend.service;

import com.talkcs.backend.dto.CalendarEventProposalResponse;
import com.talkcs.backend.dto.CalendarEventRequest;
import com.talkcs.backend.dto.CalendarEventResponse;
import com.talkcs.backend.model.*;
import com.talkcs.backend.model.CalendarEventProposal.ProposalStatus;
import com.talkcs.backend.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CalendarServiceTests {

    @Mock private CalendarEventRepository calendarEventRepository;
    @Mock private CalendarEventProposalRepository proposalRepository;
    @Mock private CategoryRepository categoryRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private CalendarService calendarService;

    private CalendarEventRequest request() {
        CalendarEventRequest r = new CalendarEventRequest();
        r.setTitle("t"); r.setDescription("d");
        r.setStartDate(LocalDate.now()); r.setEndDate(LocalDate.now().plusDays(1));
        r.setEventType("EXAM");
        return r;
    }

    private CalendarEvent event(long id, LocalDate start, boolean isPublic, User creator) {
        return CalendarEvent.builder().id(id).title("e" + id).startDate(start).endDate(start)
            .eventType(EventType.EXAM).publicEvent(isPublic).createdBy(creator).build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void getAllVisibleEvents_returnsPublicAndOwnPrivateEvents_sortedByDate() {
        User me = User.builder().id(3L).username("me").email("me@t.com").role("STUDENT").build();
        when(userRepository.findByEmail("me@t.com")).thenReturn(Optional.of(me));
        when(calendarEventRepository.findPublicByDateRange(any(), any()))
            .thenReturn(List.of(event(2L, LocalDate.of(2026, 12, 5), true, me)));
        when(calendarEventRepository.findPrivateByUserAndDateRange(eq(3L), any(), any()))
            .thenReturn(List.of(event(1L, LocalDate.of(2026, 1, 9), false, me)));

        var result = calendarService.getAllVisibleEvents(null, "me@t.com");

        List<CalendarEventResponse> events = (List<CalendarEventResponse>) result.get("events");
        assertThat(events).extracting(CalendarEventResponse::getId).containsExactly(1L, 2L);
        assertThat(result).doesNotContainKey("month");
    }

    @Test
    void getEventsByMonth_queriesTheWholeMonth() {
        User me = User.builder().id(3L).email("me@t.com").role("STUDENT").build();
        when(userRepository.findByEmail("me@t.com")).thenReturn(Optional.of(me));

        var result = calendarService.getEventsByMonth(2026, 2, null, "me@t.com");

        verify(calendarEventRepository).findPublicByDateRange(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28));
        assertThat(result).containsEntry("year", 2026).containsEntry("month", 2);
    }

    @Test
    void createEvent_markedPublicForAdmin() {
        User admin = User.builder().id(1L).email("a@t.com").role("ADMIN").build();
        when(userRepository.findByEmail("a@t.com")).thenReturn(Optional.of(admin));
        when(calendarEventRepository.save(any())).thenAnswer(inv -> {
            CalendarEvent e = inv.getArgument(0); e.setId(10L); return e;
        });

        CalendarEventResponse out = calendarService.createEvent(request(), "a@t.com");
        assertThat(out).isNotNull();
    }

    @Test
    void createEvent_markedPrivateForStudent() {
        User student = User.builder().id(1L).email("s@t.com").role("STUDENT").build();
        when(userRepository.findByEmail("s@t.com")).thenReturn(Optional.of(student));
        when(calendarEventRepository.save(any())).thenAnswer(inv -> {
            CalendarEvent e = inv.getArgument(0); return e;
        });

        calendarService.createEvent(request(), "s@t.com");
        verify(calendarEventRepository).save(argThat(e -> !e.isPublicEvent()));
    }

    @Test
    void submitProposal_persistsPending() {
        User u = User.builder().id(1L).email("u@t.com").build();
        when(userRepository.findByEmail("u@t.com")).thenReturn(Optional.of(u));
        when(proposalRepository.save(any())).thenAnswer(inv -> {
            CalendarEventProposal p = inv.getArgument(0); p.setId(7L); return p;
        });

        CalendarEventProposalResponse out = calendarService.submitProposal(request(), "u@t.com");
        assertThat(out).isNotNull();
    }

    @Test
    void approveProposal_createsEventAndMarksApproved() {
        User u = User.builder().id(1L).username("u").build();
        CalendarEventProposal p = CalendarEventProposal.builder()
            .id(5L).title("t").description("d").startDate(LocalDate.now()).endDate(LocalDate.now())
            .eventType(EventType.LECTURE).submittedBy(u).status(ProposalStatus.PENDING).build();
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(p));
        when(calendarEventRepository.save(any())).thenAnswer(inv -> {
            CalendarEvent e = inv.getArgument(0); e.setId(11L); return e;
        });

        calendarService.approveProposal(5L);
        assertThat(p.getStatus()).isEqualTo(ProposalStatus.APPROVED);
        verify(proposalRepository).save(p);
    }

    @Test
    void rejectProposal_setsRejectedAndStoresNote() {
        CalendarEventProposal p = CalendarEventProposal.builder()
            .id(5L).status(ProposalStatus.PENDING).submittedBy(User.builder().id(1L).build())
            .eventType(EventType.EXAM).startDate(LocalDate.now()).endDate(LocalDate.now()).build();
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(p));
        when(proposalRepository.save(any())).thenReturn(p);

        calendarService.rejectProposal(5L, "no");
        assertThat(p.getStatus()).isEqualTo(ProposalStatus.REJECTED);
        assertThat(p.getAdminNote()).isEqualTo("no");
    }

    @Test
    void rejectProposal_refusesNoteLongerThanColumn() {
        CalendarEventProposal p = CalendarEventProposal.builder()
            .id(5L).status(ProposalStatus.PENDING).submittedBy(User.builder().id(1L).build())
            .eventType(EventType.EXAM).startDate(LocalDate.now()).endDate(LocalDate.now()).build();
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(p));

        assertThatThrownBy(() -> calendarService.rejectProposal(5L, "x".repeat(256)))
            .hasMessage("The note can be at most 255 characters");
        assertThat(p.getStatus()).isEqualTo(ProposalStatus.PENDING);
        verify(proposalRepository, never()).save(any());
    }

    @Test
    void updateEvent_blocksNonOwnerNonAdmin() {
        User owner = User.builder().id(1L).build();
        User other = User.builder().id(2L).email("x@t.com").role("STUDENT").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).createdBy(owner).build();
        when(calendarEventRepository.findById(7L)).thenReturn(Optional.of(e));
        when(userRepository.findByEmail("x@t.com")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> calendarService.updateEvent(7L, request(), "x@t.com"))
            .hasMessage("Unauthorized");
    }

    @Test
    void deleteEvent_allowsAdminOnPublicEvent() {
        User admin = User.builder().id(2L).email("a@t.com").role("ADMIN").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(true).createdBy(User.builder().id(1L).build()).build();
        when(calendarEventRepository.findById(7L)).thenReturn(Optional.of(e));
        when(userRepository.findByEmail("a@t.com")).thenReturn(Optional.of(admin));

        calendarService.deleteEvent(7L, "a@t.com");
        verify(calendarEventRepository).deleteById(7L);
    }

    @Test
    void getPendingProposals_filtersToPending() {
        when(proposalRepository.findByStatusOrderByCreatedAtDesc(ProposalStatus.PENDING))
            .thenReturn(List.of(CalendarEventProposal.builder().id(1L).submittedBy(User.builder().id(1L).build())
                .startDate(LocalDate.now()).endDate(LocalDate.now()).eventType(EventType.EXAM).build()));
        assertThat(calendarService.getPendingProposals()).hasSize(1);
    }

    // --- proposal status guard ---

    private CalendarEventProposal proposalWithStatus(ProposalStatus status) {
        return CalendarEventProposal.builder()
            .id(5L).title("t").startDate(LocalDate.now()).endDate(LocalDate.now())
            .eventType(EventType.EXAM).submittedBy(User.builder().id(1L).build()).status(status).build();
    }

    @Test
    void approveProposal_rejectsAlreadyApproved() {
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(proposalWithStatus(ProposalStatus.APPROVED)));
        assertThatThrownBy(() -> calendarService.approveProposal(5L))
            .hasMessage("Only pending proposals can be approved or rejected");
        verify(calendarEventRepository, never()).save(any());
        verify(proposalRepository, never()).save(any());
    }

    @Test
    void approveProposal_rejectsRejected() {
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(proposalWithStatus(ProposalStatus.REJECTED)));
        assertThatThrownBy(() -> calendarService.approveProposal(5L))
            .hasMessage("Only pending proposals can be approved or rejected");
        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void rejectProposal_rejectsAlreadyApproved() {
        CalendarEventProposal p = proposalWithStatus(ProposalStatus.APPROVED);
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(p));
        assertThatThrownBy(() -> calendarService.rejectProposal(5L, "late"))
            .hasMessage("Only pending proposals can be approved or rejected");
        assertThat(p.getStatus()).isEqualTo(ProposalStatus.APPROVED);
        assertThat(p.getAdminNote()).isNull();
        verify(proposalRepository, never()).save(any());
    }

    @Test
    void rejectProposal_rejectsAlreadyRejected() {
        when(proposalRepository.findById(5L)).thenReturn(Optional.of(proposalWithStatus(ProposalStatus.REJECTED)));
        assertThatThrownBy(() -> calendarService.rejectProposal(5L, "again"))
            .hasMessage("Only pending proposals can be approved or rejected");
        verify(proposalRepository, never()).save(any());
    }

    // --- update/delete permissions ---

    private void givenEventAndUser(CalendarEvent e, User u) {
        when(calendarEventRepository.findById(e.getId())).thenReturn(Optional.of(e));
        when(userRepository.findByEmail(u.getEmail())).thenReturn(Optional.of(u));
    }

    @Test
    void updateEvent_professorCanEditPublicEvent() {
        User prof = User.builder().id(2L).email("p@t.com").role("PROFESSOR").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(true).createdBy(User.builder().id(1L).build()).build();
        givenEventAndUser(e, prof);
        when(calendarEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        calendarService.updateEvent(7L, request(), "p@t.com");
        verify(calendarEventRepository).save(e);
    }

    @Test
    void updateEvent_studentCannotEditOwnApprovedPublicEvent() {
        User student = User.builder().id(1L).email("s@t.com").role("STUDENT").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(true).createdBy(student).build();
        givenEventAndUser(e, student);

        assertThatThrownBy(() -> calendarService.updateEvent(7L, request(), "s@t.com")).hasMessage("Unauthorized");
        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void deleteEvent_studentCannotDeleteOwnApprovedPublicEvent() {
        User student = User.builder().id(1L).email("s@t.com").role("STUDENT").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(true).createdBy(student).build();
        givenEventAndUser(e, student);

        assertThatThrownBy(() -> calendarService.deleteEvent(7L, "s@t.com")).hasMessage("Unauthorized");
        verify(calendarEventRepository, never()).deleteById(any());
    }

    @Test
    void updateEvent_ownerCanEditOwnPrivateEvent() {
        User student = User.builder().id(1L).email("s@t.com").role("STUDENT").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(false).createdBy(student).build();
        givenEventAndUser(e, student);
        when(calendarEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        calendarService.updateEvent(7L, request(), "s@t.com");
        verify(calendarEventRepository).save(e);
    }

    @Test
    void deleteEvent_ownerCanDeleteOwnPrivateEvent() {
        User student = User.builder().id(1L).email("s@t.com").role("STUDENT").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(false).createdBy(student).build();
        givenEventAndUser(e, student);

        calendarService.deleteEvent(7L, "s@t.com");
        verify(calendarEventRepository).deleteById(7L);
    }

    @Test
    void updateEvent_adminCannotEditAnotherUsersPrivateEvent() {
        User admin = User.builder().id(2L).email("a@t.com").role("ADMIN").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(false).createdBy(User.builder().id(1L).build()).build();
        givenEventAndUser(e, admin);

        assertThatThrownBy(() -> calendarService.updateEvent(7L, request(), "a@t.com")).hasMessage("Unauthorized");
        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void deleteEvent_professorCannotDeleteAnotherUsersPrivateEvent() {
        User prof = User.builder().id(2L).email("p@t.com").role("PROFESSOR").build();
        CalendarEvent e = CalendarEvent.builder().id(7L).publicEvent(false).createdBy(User.builder().id(1L).build()).build();
        givenEventAndUser(e, prof);

        assertThatThrownBy(() -> calendarService.deleteEvent(7L, "p@t.com")).hasMessage("Unauthorized");
        verify(calendarEventRepository, never()).deleteById(any());
    }

    // --- archived category ---

    private Category archivedCategory() {
        return Category.builder().id(9L).name("old").archived(true).build();
    }

    @Test
    void createEvent_rejectsArchivedCategory() {
        User admin = User.builder().id(1L).email("a@t.com").role("ADMIN").build();
        when(userRepository.findByEmail("a@t.com")).thenReturn(Optional.of(admin));
        when(categoryRepository.findById(9L)).thenReturn(Optional.of(archivedCategory()));
        CalendarEventRequest r = request();
        r.setCategoryId(9L);

        assertThatThrownBy(() -> calendarService.createEvent(r, "a@t.com")).hasMessage("Category is archived");
        verify(calendarEventRepository, never()).save(any());
    }

    @Test
    void createEvent_acceptsActiveCategory() {
        User admin = User.builder().id(1L).email("a@t.com").role("ADMIN").build();
        Category active = Category.builder().id(9L).name("cs").build();
        when(userRepository.findByEmail("a@t.com")).thenReturn(Optional.of(admin));
        when(categoryRepository.findById(9L)).thenReturn(Optional.of(active));
        when(calendarEventRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        CalendarEventRequest r = request();
        r.setCategoryId(9L);

        calendarService.createEvent(r, "a@t.com");
        verify(calendarEventRepository).save(argThat(e -> e.getCategory() == active));
    }

    @Test
    void submitProposal_rejectsArchivedCategory() {
        User u = User.builder().id(1L).email("u@t.com").role("STUDENT").build();
        when(userRepository.findByEmail("u@t.com")).thenReturn(Optional.of(u));
        when(categoryRepository.findById(9L)).thenReturn(Optional.of(archivedCategory()));
        CalendarEventRequest r = request();
        r.setCategoryId(9L);

        assertThatThrownBy(() -> calendarService.submitProposal(r, "u@t.com")).hasMessage("Category is archived");
        verify(proposalRepository, never()).save(any());
    }
}
