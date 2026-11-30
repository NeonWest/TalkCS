package com.talkcs.backend.dto;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import lombok.Data;

@Data
public class VoteRequest {
    private int value;

    @JsonIgnore
    @AssertTrue(message = "Vote value must be 1 or -1")
    public boolean isValueAllowed() {
        return value == 1 || value == -1;
    }
}
