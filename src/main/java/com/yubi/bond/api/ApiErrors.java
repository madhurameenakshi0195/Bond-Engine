package com.yubi.bond.api;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.yubi.bond.core.PricingException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Invalid input is always a clean 400, never a stack trace or a 500. Body:
 * {"error": "<what is wrong>", "field": "<offending field, when known>"}.
 */
@RestControllerAdvice
public class ApiErrors {

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException e) {
        return body(e.getMessage(), e instanceof PricingException pe ? pe.field() : null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadable(HttpMessageNotReadableException e) {
        // Walk the cause chain: a rule violated inside a record constructor (PricingException) is the most
        // precise answer; otherwise a Jackson type/format problem tells us the JSON path and the bad value.
        JsonMappingException mapping = null;
        for (Throwable t = e; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof PricingException pe) return body(pe.getMessage(), pe.field());
            if (mapping == null && t instanceof JsonMappingException jme) mapping = jme;
        }
        if (mapping instanceof InvalidFormatException ife) {
            String value = String.valueOf(ife.getValue());
            if (value.length() > 60) value = value.substring(0, 60) + "...";
            String type = ife.getTargetType() == null ? "expected type" : ife.getTargetType().getSimpleName();
            return body("invalid value '" + value + "' (expected " + type + ")", path(ife));
        }
        if (mapping != null) return body(mapping.getOriginalMessage(), path(mapping));
        return body("request body is missing or is not valid JSON", null);
    }

    private static String path(JsonMappingException jme) {
        StringBuilder sb = new StringBuilder();
        for (JsonMappingException.Reference ref : jme.getPath()) {
            if (ref.getFieldName() != null) {
                if (sb.length() > 0) sb.append('.');
                sb.append(ref.getFieldName());
            } else if (ref.getIndex() >= 0) {
                sb.append('[').append(ref.getIndex()).append(']');
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static ResponseEntity<Map<String, String>> body(String message, String field) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("error", String.valueOf(message));
        if (field != null) m.put("field", field);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(m);
    }
}