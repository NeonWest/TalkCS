package com.talkcs.backend.dto;

/** What the download endpoint needs to stream an uploaded file. */
public record ResourceDownload(String filePath, String fileName, String fileType) {
}
