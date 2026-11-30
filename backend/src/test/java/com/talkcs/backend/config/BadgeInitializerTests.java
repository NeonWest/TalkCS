package com.talkcs.backend.config;

import com.talkcs.backend.model.Badge;
import com.talkcs.backend.repository.BadgeRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** The twelve milestone badges are inserted on the first start-up only. */
@ExtendWith(MockitoExtension.class)
class BadgeInitializerTests {

    @Mock private BadgeRepository badgeRepository;
    @InjectMocks private BadgeInitializer initializer;

    @Test
    void firstStart_insertsAllTwelveMilestoneBadges() {
        when(badgeRepository.findByName(anyString())).thenReturn(Optional.empty());

        initializer.run();

        verify(badgeRepository, times(12)).save(any(Badge.class));
    }

    @Test
    void laterStart_doesNotInsertExistingBadgesAgain() {
        when(badgeRepository.findByName(anyString())).thenReturn(Optional.of(new Badge()));

        initializer.run();

        verify(badgeRepository, never()).save(any());
    }
}
