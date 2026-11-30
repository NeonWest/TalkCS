package com.talkcs.backend.controller;

import com.talkcs.backend.dto.BadgeResponse;
import com.talkcs.backend.service.BadgeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class BadgeController {
    private final BadgeService badgeService;

    @GetMapping("/{username}/badges")
    public List<BadgeResponse> getBadges(@PathVariable String username) {
        return badgeService.getBadgesForUsername(username);
    }
}
