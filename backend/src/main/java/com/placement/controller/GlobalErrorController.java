package com.placement.controller;

import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

@Controller
public class GlobalErrorController implements ErrorController {

    @RequestMapping("/error")
    public ResponseEntity<Map<String, Object>> handleError(HttpServletRequest request) {
        Map<String, Object> errorResponse = new HashMap<>();

        Object statusAttr = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int statusCode = 500;
        if (statusAttr != null) {
            try {
                statusCode = Integer.parseInt(statusAttr.toString().trim());
            } catch (NumberFormatException ignored) {
                statusCode = 500;
            }
        }

        HttpStatus resolved = HttpStatus.resolve(statusCode);
        if (resolved == null) {
            resolved = HttpStatus.INTERNAL_SERVER_ERROR;
            statusCode = resolved.value();
        }

        // Never echo raw container/exception messages from RequestDispatcher.ERROR_MESSAGE
        String safeMessage;
        if (resolved.is5xxServerError()) {
            safeMessage = "Internal server error";
        } else if (statusCode == 404) {
            safeMessage = "Endpoint not found";
        } else if (statusCode == 405) {
            safeMessage = "Method not allowed";
        } else if (statusCode == 401) {
            safeMessage = "Authentication required";
        } else if (statusCode == 403) {
            safeMessage = "Access denied";
        } else {
            safeMessage = resolved.getReasonPhrase();
        }

        errorResponse.put("status", statusCode);
        errorResponse.put("message", safeMessage);
        errorResponse.put("error", resolved.is5xxServerError() ? "Internal server error" : resolved.getReasonPhrase());

        return ResponseEntity.status(resolved).body(errorResponse);
    }
}
