package com.talkcs.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTests {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void databaseErrorsDoNotLeakSql() {
        var ex = new DataIntegrityViolationException(
            "could not execute statement [ERROR: value too long for type character varying(255)] [insert into posts (title) values (?)]");

        ResponseEntity<String> response = handler.handleDataAccess(ex);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody())
            .doesNotContain("insert", "varying", "posts")
            .contains("could not be saved");
    }

    @Test
    void validationErrorsArePlainTextPerField() throws Exception {
        var binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "title", "size must be between 0 and 255"));
        binding.addError(new FieldError("request", "name", "must not be blank"));
        var parameter = new MethodParameter(Object.class.getMethod("toString"), -1);

        ResponseEntity<String> response = handler.handleValidation(new MethodArgumentNotValidException(parameter, binding));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isEqualTo("name: must not be blank; title: size must be between 0 and 255");
    }

    @Test
    void serviceMessagesAreStillShown() {
        ResponseEntity<String> response = handler.handleRuntimeException(new RuntimeException("Cannot remove the last admin"));

        assertThat(response.getBody()).isEqualTo("Cannot remove the last admin");
    }
}
