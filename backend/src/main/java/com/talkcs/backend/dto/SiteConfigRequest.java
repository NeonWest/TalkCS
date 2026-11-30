package com.talkcs.backend.dto;

import lombok.Data;

/** Partial update of the branding settings; fields left null are not changed. */
@Data
public class SiteConfigRequest {
    private String siteName;
    private String siteTagline;
    private String primaryColor;
    private String logoUrl;
}
