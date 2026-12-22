package zsj;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibiliframework.handler.GlobalExceptionHandler;
import zsj.bilibilinteraction.controller.WatchHistoryController;
import zsj.bilibilinteraction.pojo.dto.HistoryListDTO;
import zsj.bilibilinteraction.pojo.dto.ProgressReportDTO;
import zsj.bilibilinteraction.pojo.vo.HistoryProgressVO;
import zsj.bilibilinteraction.service.WatchHistoryService;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WatchHistoryControllerTests {

    private WatchHistoryService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        service = mock(WatchHistoryService.class);
        mvc = MockMvcBuilders.standaloneSetup(new WatchHistoryController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void reportProgress_should_forward_body_and_return_progress_envelope() throws Exception {
        when(service.reportProgress(any(), any())).thenAnswer(invocation -> {
            ProgressReportDTO dto = invocation.getArgument(1);
            HistoryProgressVO vo = new HistoryProgressVO();
            vo.setVideoId(100L);
            vo.setProgressSeconds(Math.min(dto.getProgressSeconds(), 60));
            vo.setLastWatchTime(LocalDateTime.of(2026, 12, 21, 22, 30));
            return Result.ok(vo);
        });

        mvc.perform(put("/videos/100/progress")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"progressSeconds\":95}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.videoId").value("100"))
                .andExpect(jsonPath("$.data.progressSeconds").value(60))
                .andExpect(jsonPath("$.data.lastWatchTime").value("2026-12-21 22:30:00"));

        ArgumentCaptor<Long> idCaptor = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<ProgressReportDTO> dtoCaptor = ArgumentCaptor.forClass(ProgressReportDTO.class);
        verify(service).reportProgress(idCaptor.capture(), dtoCaptor.capture());
        assertThat(idCaptor.getValue()).isEqualTo(100L);
        assertThat(dtoCaptor.getValue().getProgressSeconds()).isEqualTo(95);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"progressSeconds\":-1}", "{\"progressSeconds\":86401}"})
    void reportProgress_should_reject_missing_or_out_of_range_progress(String body) throws Exception {
        mvc.perform(put("/videos/100/progress")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));

        verifyNoInteractions(service);
    }

    @Test
    void listHistory_should_return_empty_page_envelope_and_forward_default_paging() throws Exception {
        when(service.listHistory(any())).thenReturn(Result.ok(PageVO.of(List.of(), 0, 1, 10)));

        mvc.perform(get("/users/me/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.records").isEmpty())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.data.size").value(10))
                .andExpect(jsonPath("$.data.pages").value(0));

        ArgumentCaptor<HistoryListDTO> captor = ArgumentCaptor.forClass(HistoryListDTO.class);
        verify(service).listHistory(captor.capture());
        assertThat(captor.getValue().getPage()).isEqualTo(1);
        assertThat(captor.getValue().getSize()).isEqualTo(10);
    }

    @ParameterizedTest
    @CsvSource({
            "page=0,40000",
            "page=-1,40000",
            "size=0,40000",
            "size=51,40000",
            "page=abc,40002",
            "size=abc,40002"
    })
    void listHistory_should_reject_invalid_paging(String query, int code) throws Exception {
        mvc.perform(get("/users/me/history?" + query))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));

        verifyNoInteractions(service);
    }

    @Test
    void deleteEndpoints_should_delegate_and_return_success() throws Exception {
        when(service.deleteHistory(any())).thenReturn(Result.ok());
        when(service.clearHistory()).thenReturn(Result.ok());

        mvc.perform(delete("/users/me/history/100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
        mvc.perform(delete("/users/me/history"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        ArgumentCaptor<Long> idCaptor = ArgumentCaptor.forClass(Long.class);
        verify(service).deleteHistory(idCaptor.capture());
        assertThat(idCaptor.getValue()).isEqualTo(100L);
        verify(service).clearHistory();
    }
}
