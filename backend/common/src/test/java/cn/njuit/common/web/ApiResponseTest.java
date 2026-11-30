package cn.njuit.common.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.NoHandlerFoundException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Implements: [T002] 统一响应体与错误出口。
 */
class ApiResponseTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void serializesFourFields() throws Exception {
        String json = mapper.writeValueAsString(ApiResponse.ok("data"));
        @SuppressWarnings("unchecked")
        Map<String, Object> body = mapper.readValue(json, Map.class);

        assertThat(body).containsKeys("code", "message", "data", "traceId");
        assertThat(body.get("code")).isEqualTo(0);
        assertThat(body.get("data")).isEqualTo("data");
    }

    @Test
    void notFoundProducesJsonBody() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleNotFound(new NoHandlerFoundException("GET", "/api/v1/none", null));

        assertThat(response.getStatusCodeValue()).isEqualTo(404);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(ErrorCode.NOT_FOUND.code());
        assertThat(response.getBody().getMessage()).isNotBlank();
    }

    @Test
    void errorCodesFollowSegmentRule() {
        assertThat(ErrorCode.SUCCESS.code()).isZero();
        for (ErrorCode code : ErrorCode.values()) {
            if (code != ErrorCode.SUCCESS) {
                assertThat(code.code() / 1000).isBetween(1, 5);
            }
        }
        assertThat(ErrorCode.AUDIT_UNAVAILABLE.httpStatus()).isEqualTo(503);
        assertThat(ErrorCode.fromCode(9999)).isEqualTo(ErrorCode.INTERNAL_ERROR);
    }
}
