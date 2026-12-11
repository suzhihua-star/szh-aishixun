package cn.njuit.data.interfaces.web;

import cn.njuit.common.web.ApiResponse;
import cn.njuit.common.web.ErrorCode;
import cn.njuit.data.interfaces.web.dto.AuthorizeRequest;
import cn.njuit.data.interfaces.web.dto.SourceView;
import cn.njuit.data.persistence.DataSourceMapper;
import cn.njuit.data.persistence.SourceRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 来源授权入口：只有 SYSTEM_ADMIN 能执行，且授权人必须落到 authorized_by（AC-02 / AC-21）。
 */
class SourceControllerTest {

    private DataSourceMapper mapper;
    private SourceController controller;
    private SourceRecord source;

    @BeforeEach
    void setUp() {
        mapper = mock(DataSourceMapper.class);
        controller = new SourceController(mapper);
        source = new SourceRecord();
        source.setId(9L);
        source.setSourceCode("TEST-SOURCE");
        source.setSourceName("测试来源");
        source.setSourceType("MANUAL");
        source.setStatus("ACTIVE");
        source.setAuthorized(false);
        when(mapper.findById(9L)).thenReturn(source);
    }

    @Test
    void systemAdminCanAuthorizeAndOperatorIsRecorded() {
        AuthorizeRequest request = new AuthorizeRequest();
        request.setDocRef("DOC-2026-01");

        ResponseEntity<ApiResponse<SourceView>> response =
                controller.authorize(9L, request, 1L, "SYSTEM_ADMIN");

        assertEquals(200, response.getStatusCodeValue());
        assertTrue(response.getBody().isSuccess());
        verify(mapper).authorize(eq(9L), eq("DOC-2026-01"), any(LocalDate.class), eq(1L));
    }

    @Test
    void nonAdminIsDeniedBeforeAnyWrite() {
        ResponseEntity<ApiResponse<SourceView>> response =
                controller.authorize(9L, new AuthorizeRequest(), 4L, "DATA_ANALYST");

        assertEquals(403, response.getStatusCodeValue());
        assertEquals(ErrorCode.ROLE_DENIED.code(), response.getBody().getCode());
        verify(mapper, never()).findById(anyLong());
        verify(mapper, never()).authorize(anyLong(), anyString(), any(LocalDate.class), anyLong());
    }

    @Test
    void missingRoleHeaderIsDenied() {
        ResponseEntity<ApiResponse<SourceView>> response =
                controller.authorize(9L, new AuthorizeRequest(), 1L, null);

        assertEquals(403, response.getStatusCodeValue());
        verify(mapper, never()).findById(anyLong());
    }

    @Test
    void missingOperatorHeaderIsDenied() {
        ResponseEntity<ApiResponse<SourceView>> response =
                controller.authorize(9L, new AuthorizeRequest(), null, "SYSTEM_ADMIN");

        assertEquals(403, response.getStatusCodeValue());
        assertEquals(ErrorCode.ROLE_DENIED.code(), response.getBody().getCode());
        verify(mapper, never()).findById(anyLong());
        verify(mapper, never()).authorize(anyLong(), anyString(), any(LocalDate.class), anyLong());
    }
}
