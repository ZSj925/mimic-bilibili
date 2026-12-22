package zsj;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibilinteraction.mapper.WatchHistoryMapper;
import zsj.bilibilinteraction.pojo.dto.HistoryListDTO;
import zsj.bilibilinteraction.pojo.dto.ProgressReportDTO;
import zsj.bilibilinteraction.pojo.entity.WatchHistoryEntity;
import zsj.bilibilinteraction.pojo.vo.HistoryProgressVO;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoRow;
import zsj.bilibilinteraction.pojo.vo.HistoryVideoVO;
import zsj.bilibilinteraction.service.impl.WatchHistoryServiceImpl;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.entity.VideoEntity;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class WatchHistoryServiceTests {

    private static final long USER_ID = 7L;
    private static final long VIDEO_ID = 100L;

    private WatchHistoryMapper watchHistoryMapper;
    private VideoMapper videoMapper;
    private UserMapper userMapper;
    private WatchHistoryServiceImpl service;

    @BeforeEach
    void setUp() {
        watchHistoryMapper = mock(WatchHistoryMapper.class);
        videoMapper = mock(VideoMapper.class);
        userMapper = mock(UserMapper.class);
        service = new WatchHistoryServiceImpl(watchHistoryMapper, videoMapper, userMapper);
    }

    @Test
    void reportProgress_should_upsert_current_user_and_clamp_to_duration() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(video(1, 60));
        ProgressReportDTO dto = new ProgressReportDTO();
        dto.setProgressSeconds(95);

        HistoryProgressVO vo;
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<HistoryProgressVO> result = service.reportProgress(VIDEO_ID, dto);

            assertThat(result.getCode()).isZero();
            vo = result.getData();
            assertThat(vo.getVideoId()).isEqualTo(VIDEO_ID);
            assertThat(vo.getProgressSeconds()).isEqualTo(60);
            assertThat(vo.getLastWatchTime()).isNotNull();
        }

        ArgumentCaptor<Long> idCaptor = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Long> userCaptor = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Long> videoCaptor = ArgumentCaptor.forClass(Long.class);
        ArgumentCaptor<Integer> progressCaptor = ArgumentCaptor.forClass(Integer.class);
        ArgumentCaptor<LocalDateTime> timeCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(watchHistoryMapper).upsertProgress(idCaptor.capture(), userCaptor.capture(),
                videoCaptor.capture(), progressCaptor.capture(), timeCaptor.capture());
        assertThat(idCaptor.getValue()).isNotNull();
        assertThat(userCaptor.getValue()).isEqualTo(USER_ID);
        assertThat(videoCaptor.getValue()).isEqualTo(VIDEO_ID);
        assertThat(progressCaptor.getValue()).isEqualTo(60);
        assertThat(vo.getLastWatchTime()).isEqualTo(timeCaptor.getValue());
        verify(videoMapper).selectById(VIDEO_ID);
        verifyNoMoreInteractions(videoMapper);
        verifyNoInteractions(userMapper);
    }

    @Test
    void reportProgress_should_reject_missing_or_unpublished_video() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(null, video(2, 60));
        ProgressReportDTO dto = new ProgressReportDTO();
        dto.setProgressSeconds(10);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            assertBusinessError(ResultCode.VIDEO_NOT_FOUND, () -> service.reportProgress(VIDEO_ID, dto));
            assertBusinessError(ResultCode.VIDEO_NOT_FOUND, () -> service.reportProgress(VIDEO_ID, dto));
        }

        verifyNoInteractions(watchHistoryMapper, userMapper);
        verify(videoMapper, times(2)).selectById(VIDEO_ID);
        verifyNoMoreInteractions(videoMapper);
    }

    @Test
    void listHistory_should_query_current_user_and_map_progress_and_page_meta() {
        HistoryVideoRow first = row(101L, 2L, "最近观看的视频", 33,
                LocalDateTime.of(2026, 12, 21, 22, 30));
        HistoryVideoRow second = row(100L, 1L, "更早观看的视频", 60,
                LocalDateTime.of(2026, 12, 21, 21, 0));
        Page<HistoryVideoRow> mapperPage = new Page<>(2, 3);
        mapperPage.setRecords(List.of(first, second));
        mapperPage.setTotal(23);

        when(watchHistoryMapper.selectHistoryPage(any(), any())).thenReturn(mapperPage);
        // 作者批量查询结果故意与历史行顺序相反，确认列表仍按 Mapper 返回顺序组装
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(author(1L, "作者一"), author(2L, "作者二")));

        HistoryListDTO query = new HistoryListDTO();
        query.setPage(2);
        query.setSize(3);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<PageVO<HistoryVideoVO>> result = service.listHistory(query);

            assertThat(result.getCode()).isZero();
            PageVO<HistoryVideoVO> page = result.getData();
            assertThat(page.getTotal()).isEqualTo(23);
            assertThat(page.getPage()).isEqualTo(2);
            assertThat(page.getSize()).isEqualTo(3);
            assertThat(page.getPages()).isEqualTo(8);
            assertThat(page.getRecords()).extracting(HistoryVideoVO::getId)
                    .containsExactly(101L, 100L);

            HistoryVideoVO recent = page.getRecords().get(0);
            assertThat(recent.getTitle()).isEqualTo("最近观看的视频");
            assertThat(recent.getCoverUrl()).isEqualTo("https://oss.example.com/cover-101.png");
            assertThat(recent.getDuration()).isEqualTo(60);
            assertThat(recent.getPlayCount()).isEqualTo(10);
            assertThat(recent.getDanmakuCount()).isEqualTo(2);
            assertThat(recent.getCreateTime()).isEqualTo(LocalDateTime.of(2026, 12, 20, 10, 0));
            assertThat(recent.getProgressSeconds()).isEqualTo(33);
            assertThat(recent.getLastWatchTime()).isEqualTo(LocalDateTime.of(2026, 12, 21, 22, 30));
            assertThat(recent.getAuthor().getId()).isEqualTo(2L);
            assertThat(recent.getAuthor().getNickname()).isEqualTo("作者二");
            assertThat(recent.getAuthor().getAvatar()).isEqualTo("https://oss.example.com/avatar-2.png");

            HistoryVideoVO earlier = page.getRecords().get(1);
            assertThat(earlier.getId()).isEqualTo(100L);
            assertThat(earlier.getProgressSeconds()).isEqualTo(60);
            assertThat(earlier.getAuthor().getId()).isEqualTo(1L);
            assertThat(earlier.getAuthor().getNickname()).isEqualTo("作者一");
        }

        ArgumentCaptor<IPage<HistoryVideoRow>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        ArgumentCaptor<Long> userCaptor = ArgumentCaptor.forClass(Long.class);
        verify(watchHistoryMapper).selectHistoryPage(pageCaptor.capture(), userCaptor.capture());
        assertThat(userCaptor.getValue()).isEqualTo(USER_ID);
        assertThat(pageCaptor.getValue().getCurrent()).isEqualTo(2);
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(3);

        ArgumentCaptor<Collection<Long>> authorIdsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(userMapper).selectBatchIds(authorIdsCaptor.capture());
        assertThat(authorIdsCaptor.getValue()).containsExactlyInAnyOrder(1L, 2L);
        verifyNoInteractions(videoMapper);
    }

    @Test
    void listHistory_should_return_empty_page_with_default_paging_and_skip_author_query() {
        Page<HistoryVideoRow> mapperPage = new Page<>(1, 10);
        mapperPage.setRecords(List.of());
        mapperPage.setTotal(0);
        when(watchHistoryMapper.selectHistoryPage(any(), any())).thenReturn(mapperPage);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<PageVO<HistoryVideoVO>> result = service.listHistory(new HistoryListDTO());

            assertThat(result.getCode()).isZero();
            PageVO<HistoryVideoVO> page = result.getData();
            assertThat(page.getRecords()).isEmpty();
            assertThat(page.getTotal()).isZero();
            assertThat(page.getPage()).isEqualTo(1);
            assertThat(page.getSize()).isEqualTo(10);
            assertThat(page.getPages()).isZero();
        }

        ArgumentCaptor<IPage<HistoryVideoRow>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        ArgumentCaptor<Long> userCaptor = ArgumentCaptor.forClass(Long.class);
        verify(watchHistoryMapper).selectHistoryPage(pageCaptor.capture(), userCaptor.capture());
        assertThat(pageCaptor.getValue().getCurrent()).isEqualTo(1);
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(10);
        assertThat(userCaptor.getValue()).isEqualTo(USER_ID);
        verify(userMapper, never()).selectBatchIds(any());
        verifyNoInteractions(videoMapper);
    }

    @Test
    void listHistory_should_keep_card_with_null_author_when_author_was_deleted() {
        HistoryVideoRow row = row(100L, 99L, "作者已删除的视频", 42,
                LocalDateTime.of(2026, 12, 21, 20, 0));
        Page<HistoryVideoRow> mapperPage = new Page<>(1, 10);
        mapperPage.setRecords(List.of(row));
        mapperPage.setTotal(1);
        when(watchHistoryMapper.selectHistoryPage(any(), any())).thenReturn(mapperPage);
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<PageVO<HistoryVideoVO>> result = service.listHistory(new HistoryListDTO());

            assertThat(result.getCode()).isZero();
            PageVO<HistoryVideoVO> page = result.getData();
            assertThat(page.getTotal()).isEqualTo(1);
            assertThat(page.getPages()).isEqualTo(1);
            assertThat(page.getRecords()).hasSize(1);
            HistoryVideoVO card = page.getRecords().get(0);
            assertThat(card.getId()).isEqualTo(100L);
            assertThat(card.getTitle()).isEqualTo("作者已删除的视频");
            assertThat(card.getProgressSeconds()).isEqualTo(42);
            assertThat(card.getAuthor()).isNull();
        }

        verify(userMapper).selectBatchIds(any());
        verifyNoInteractions(videoMapper);
    }

    @Test
    void deleteHistory_should_delete_only_current_users_video_without_checking_video() {
        when(watchHistoryMapper.delete(any())).thenReturn(1);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<Void> result = service.deleteHistory(VIDEO_ID);

            assertThat(result.getCode()).isZero();
            assertThat(result.getData()).isNull();
        }

        ArgumentCaptor<LambdaQueryWrapper<WatchHistoryEntity>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(watchHistoryMapper).delete(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("user_id =", "video_id =");
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains(USER_ID, VIDEO_ID);
        verifyNoInteractions(videoMapper, userMapper);
    }

    @Test
    void deleteHistory_should_be_idempotent_when_record_does_not_exist() {
        when(watchHistoryMapper.delete(any())).thenReturn(0);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<Void> result = service.deleteHistory(VIDEO_ID);

            assertThat(result.getCode()).isZero();
        }

        verify(watchHistoryMapper).delete(any());
        verifyNoInteractions(videoMapper, userMapper);
    }

    @Test
    void clearHistory_should_delete_only_current_users_rows() {
        when(watchHistoryMapper.delete(any())).thenReturn(2);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);

            Result<Void> result = service.clearHistory();

            assertThat(result.getCode()).isZero();
            assertThat(result.getData()).isNull();
        }

        ArgumentCaptor<LambdaQueryWrapper<WatchHistoryEntity>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(watchHistoryMapper).delete(captor.capture());
        assertThat(captor.getValue().getSqlSegment()).contains("user_id =").doesNotContain("video_id");
        assertThat(captor.getValue().getParamNameValuePairs().values()).contains(USER_ID);
        verifyNoInteractions(videoMapper, userMapper);
    }

    private void assertBusinessError(ResultCode expected, ThrowingRunnable call) {
        try {
            call.run();
        } catch (BusinessException e) {
            assertThat(e.getResultCode()).isEqualTo(expected);
            return;
        } catch (Throwable e) {
            throw new AssertionError("Expected BusinessException " + expected + " but got " + e, e);
        }
        throw new AssertionError("Expected BusinessException " + expected + " but no exception was thrown");
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    private VideoEntity video(int status, int duration) {
        VideoEntity video = new VideoEntity();
        video.setId(VIDEO_ID);
        video.setUserId(1L);
        video.setStatus(status);
        video.setDuration(duration);
        return video;
    }

    private HistoryVideoRow row(long videoId, long authorId, String title,
                                int progressSeconds, LocalDateTime lastWatchTime) {
        HistoryVideoRow row = new HistoryVideoRow();
        row.setVideoId(videoId);
        row.setAuthorId(authorId);
        row.setTitle(title);
        row.setCoverUrl("https://oss.example.com/cover-" + videoId + ".png");
        row.setDuration(60);
        row.setPlayCount(10);
        row.setDanmakuCount(2);
        row.setCreateTime(LocalDateTime.of(2026, 12, 20, 10, 0));
        row.setProgressSeconds(progressSeconds);
        row.setLastWatchTime(lastWatchTime);
        return row;
    }

    private UserEntity author(long id, String nickname) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setNickname(nickname);
        user.setAvatar("https://oss.example.com/avatar-" + id + ".png");
        return user;
    }
}
