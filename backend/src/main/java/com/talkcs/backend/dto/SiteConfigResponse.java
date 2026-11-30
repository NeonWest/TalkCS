package com.talkcs.backend.dto;

import lombok.*;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SiteConfigResponse {
    private Long id;
    private String siteName;
    private String siteTagline;
    private String primaryColor;
    private String logoUrl;
}
