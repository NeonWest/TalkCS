package com.talkcs.backend.dto;

import jakarta.validation.constraints.*;
import lombok.Data;
import java.util.ArrayList;
import java.util.List;

@Data
public class PostRequest {
    @NotBlank
    @Size(max = 255)
    private String title;
    @NotBlank
    @Size(max = 20000)
    private String body;
    @NotNull
    private Long categoryId;
    private List<@Size(max = 255) String> tags = new ArrayList<>();
}