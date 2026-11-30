package com.talkcs.backend.dto;

/** A resource file to download: its contents (null if missing), original name and type. */
public record ResourceDownload(byte[] data, String fileName, String fileType) {
}
