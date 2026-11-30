package com.talkcs.backend.dto;

/** Bytes of a file to send to the client, with its content type (may be null). */
public record FileContent(byte[] data, String contentType) {
}
