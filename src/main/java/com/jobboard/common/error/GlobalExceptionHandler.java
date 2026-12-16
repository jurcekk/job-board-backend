package com.jobboard.common.error;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.Comparator;
import java.util.List;

/**
 * Turns exceptions into error responses in one standard JSON format, RFC 9457 "Problem Details":
 * <pre>
 * {"title": "Conflict", "status": 409, "detail": "An account with this email already exists."}
 * </pre>
 * The standard's optional "type" field is left out, which means "a plain HTTP error".
 * The parent class, ResponseEntityExceptionHandler, already does this for Spring's own errors
 * (malformed JSON, unknown URL, wrong HTTP method, ...). We add our own exceptions and Spring
 * Security's below.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    /** 400: the request body or query parameters broke a rule (@NotBlank, @Email, ...). Lists every invalid field. */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
                                                                  HttpHeaders headers,
                                                                  HttpStatusCode status,
                                                                  WebRequest request) {
        List<FieldErrorDetail> errors = ex.getBindingResult().getFieldErrors().stream()
                // A binding failure is a value that couldn't even be converted ("workMode=MOON",
                // "page=abc"); its default message is a long Java exception text.
                .map(error -> new FieldErrorDetail(error.getField(),
                        error.isBindingFailure() ? "has an invalid value" : error.getDefaultMessage()))
                .sorted(Comparator.comparing(FieldErrorDetail::field))
                .toList();

        ProblemDetail body = ex.getBody();
        body.setTitle("Invalid request");
        body.setDetail("One or more fields are invalid.");
        body.setProperty("errors", errors);
        return handleExceptionInternal(ex, body, headers, status, request);
    }

    /** Our own exceptions (NotFoundException, ConflictException, ...): each one carries its status. */
    @ExceptionHandler(ApiException.class)
    ProblemDetail handleApiException(ApiException ex) {
        return ProblemDetail.forStatusAndDetail(ex.getStatus(), ex.getMessage());
    }

    /**
     * 401 from Spring Security: no token, or one that is broken, forged, expired or whose login has ended.
     * These errors happen in the security filters, before any controller runs; SecurityConfig hands them
     * over to us.
     */
    @ExceptionHandler(AuthenticationException.class)
    ProblemDetail handleAuthentication(AuthenticationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED,
                "Log in first. (API tools: send the token in the header 'Authorization: Bearer <token>'.)");
    }

    /**
     * 403 for a request with login cookies but without the right X-XSRF-TOKEN header (see SecurityConfig).
     * "code" lets the web app tell this apart from a wrong role: the answer brings a fresh XSRF-TOKEN cookie,
     * so the app can simply send the request again.
     */
    @ExceptionHandler(CsrfException.class)
    ProblemDetail handleCsrf(CsrfException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "This request failed a security check. Reload the page and try again.");
        problem.setProperty("code", "CSRF");
        return problem;
    }

    /** 403 from Spring Security: the token is fine, but this account's role may not use this endpoint. */
    @ExceptionHandler(AccessDeniedException.class)
    ProblemDetail handleAccessDenied(AccessDeniedException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "Your account can't use this endpoint.");
    }

    /**
     * 409 as a safety net: a database constraint (e.g. UNIQUE email) refused the change. Normally the
     * service checks first, but two identical requests at the same moment can both pass that check.
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail handleDataIntegrityViolation(DataIntegrityViolationException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "The request conflicts with existing data.");
    }
}
