package com.talkcs.backend.dto;

import com.talkcs.backend.model.*;
import com.talkcs.backend.model.CalendarEventProposal.ProposalStatus;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** Events and proposals may belong to a category or to none. */
class CalendarResponseMappingTests {

    private final User creator = User.builder().id(1L).username("anna").build();
    private final Category category = Category.builder().id(4L).name("Databases I").build();

    private CalendarEvent event(Category c) {
        return CalendarEvent.builder().id(1L).title("Exam").startDate(LocalDate.of(2026, 12, 7))
            .endDate(LocalDate.of(2026, 12, 7)).eventType(EventType.EXAM).category(c)
            .createdBy(creator).publicEvent(true).build();
    }

    private CalendarEventProposal proposal(Category c) {
        return CalendarEventProposal.builder().id(2L).title("Lecture").startDate(LocalDate.of(2026, 12, 9))
            .endDate(LocalDate.of(2026, 12, 9)).eventType(EventType.LECTURE).category(c)
            .submittedBy(creator).status(ProposalStatus.PENDING).build();
    }

    @Test
    void eventWithCategory_includesCategoryIdAndName() {
        CalendarEventResponse r = CalendarEventResponse.from(event(category));
        assertThat(r.getCategoryId()).isEqualTo(4L);
        assertThat(r.getCategoryName()).isEqualTo("Databases I");
        assertThat(r.getCreatedByUsername()).isEqualTo("anna");
        assertThat(r.getEventType()).isEqualTo("EXAM");
    }

    @Test
    void eventWithoutCategory_leavesCategoryEmpty() {
        CalendarEventResponse r = CalendarEventResponse.from(event(null));
        assertThat(r.getCategoryId()).isNull();
        assertThat(r.getCategoryName()).isNull();
    }

    @Test
    void proposalWithCategory_includesCategoryIdAndName() {
        CalendarEventProposalResponse r = CalendarEventProposalResponse.from(proposal(category));
        assertThat(r.getCategoryId()).isEqualTo(4L);
        assertThat(r.getCategoryName()).isEqualTo("Databases I");
        assertThat(r.getStatus()).isEqualTo("PENDING");
    }

    @Test
    void proposalWithoutCategory_leavesCategoryEmpty() {
        CalendarEventProposalResponse r = CalendarEventProposalResponse.from(proposal(null));
        assertThat(r.getCategoryId()).isNull();
        assertThat(r.getCategoryName()).isNull();
    }
}
