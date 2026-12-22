package zsj;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibilinteraction.mapper.VideoCoinMapper;
import zsj.bilibilinteraction.mapper.VideoFavoriteMapper;
import zsj.bilibilinteraction.mapper.VideoLikeMapper;
import zsj.bilibilinteraction.pojo.dto.FavoriteListDTO;
import zsj.bilibilinteraction.pojo.vo.FavoriteVideoRow;
import zsj.bilibilinteraction.service.impl.InteractionServiceImpl;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class FavoriteListServiceTests {

    private static final long FAVORITER_ID = 7L;

    private VideoLikeMapper videoLikeMapper;
    private VideoCoinMapper videoCoinMapper;
    private VideoFavoriteMapper videoFavoriteMapper;
    private VideoMapper videoMapper;
    private UserMapper userMapper;
    private InteractionServiceImpl service;

    @BeforeEach
    void setUp() {
        videoLikeMapper = mock(VideoLikeMapper.class);
        videoCoinMapper = mock(VideoCoinMapper.class);
        videoFavoriteMapper = mock(VideoFavoriteMapper.class);
        videoMapper = mock(VideoMapper.class);
        userMapper = mock(UserMapper.class);
        service = new InteractionServiceImpl(videoLikeMapper, videoCoinMapper,
                videoFavoriteMapper, videoMapper, userMapper);
    }

    @Test
    void listFavorites_should_query_current_user_and_keep_row_order_and_page_meta() {
        FavoriteVideoRow first = row(101L, 2L, "最近收藏的视频");
        FavoriteVideoRow second = row(100L, 1L, "更早收藏的视频");
        Page<FavoriteVideoRow> mapperPage = new Page<>(2, 3);
        mapperPage.setRecords(List.of(first, second));
        mapperPage.setTotal(23);

        when(videoFavoriteMapper.selectFavoritePage(any(), any())).thenReturn(mapperPage);
        // 作者批量查询结果故意与收藏行顺序相反，确认卡片仍按 Mapper 返回顺序组装
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(author(1L, "作者一"), author(2L, "作者二")));

        FavoriteListDTO query = new FavoriteListDTO();
        query.setPage(2);
        query.setSize(3);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(FAVORITER_ID);

            Result<PageVO<VideoCardVO>> result = service.listFavorites(query);

            assertThat(result.getCode()).isZero();
            PageVO<VideoCardVO> page = result.getData();
            assertThat(page.getTotal()).isEqualTo(23);
            assertThat(page.getPage()).isEqualTo(2);
            assertThat(page.getSize()).isEqualTo(3);
            assertThat(page.getPages()).isEqualTo(8);
            assertThat(page.getRecords()).extracting(VideoCardVO::getId)
                    .containsExactly(101L, 100L);

            VideoCardVO recent = page.getRecords().get(0);
            assertThat(recent.getTitle()).isEqualTo("最近收藏的视频");
            assertThat(recent.getCoverUrl()).isEqualTo("https://oss.example.com/cover-101.png");
            assertThat(recent.getDuration()).isEqualTo(60);
            assertThat(recent.getPlayCount()).isEqualTo(10);
            assertThat(recent.getDanmakuCount()).isEqualTo(2);
            assertThat(recent.getCreateTime()).isEqualTo(LocalDateTime.of(2026, 12, 20, 10, 0));
            assertThat(recent.getAuthor().getId()).isEqualTo(2L);
            assertThat(recent.getAuthor().getNickname()).isEqualTo("作者二");
            assertThat(recent.getAuthor().getAvatar()).isEqualTo("https://oss.example.com/avatar-2.png");

            VideoCardVO earlier = page.getRecords().get(1);
            assertThat(earlier.getId()).isEqualTo(100L);
            assertThat(earlier.getAuthor().getId()).isEqualTo(1L);
            assertThat(earlier.getAuthor().getNickname()).isEqualTo("作者一");
        }

        ArgumentCaptor<IPage<FavoriteVideoRow>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        ArgumentCaptor<Long> userCaptor = ArgumentCaptor.forClass(Long.class);
        verify(videoFavoriteMapper).selectFavoritePage(pageCaptor.capture(), userCaptor.capture());
        assertThat(userCaptor.getValue()).isEqualTo(FAVORITER_ID);
        assertThat(pageCaptor.getValue().getCurrent()).isEqualTo(2);
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(3);

        ArgumentCaptor<Collection<Long>> authorIdsCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(userMapper).selectBatchIds(authorIdsCaptor.capture());
        assertThat(authorIdsCaptor.getValue()).containsExactlyInAnyOrder(1L, 2L);
        verifyNoInteractions(videoMapper, videoLikeMapper, videoCoinMapper);
    }

    @Test
    void listFavorites_should_return_empty_page_with_default_paging_and_skip_author_query() {
        Page<FavoriteVideoRow> mapperPage = new Page<>(1, 10);
        mapperPage.setRecords(List.of());
        mapperPage.setTotal(0);
        when(videoFavoriteMapper.selectFavoritePage(any(), any())).thenReturn(mapperPage);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(FAVORITER_ID);

            Result<PageVO<VideoCardVO>> result = service.listFavorites(new FavoriteListDTO());

            assertThat(result.getCode()).isZero();
            PageVO<VideoCardVO> page = result.getData();
            assertThat(page.getRecords()).isEmpty();
            assertThat(page.getTotal()).isZero();
            assertThat(page.getPage()).isEqualTo(1);
            assertThat(page.getSize()).isEqualTo(10);
            assertThat(page.getPages()).isZero();
        }

        ArgumentCaptor<IPage<FavoriteVideoRow>> pageCaptor = ArgumentCaptor.forClass(IPage.class);
        ArgumentCaptor<Long> userCaptor = ArgumentCaptor.forClass(Long.class);
        verify(videoFavoriteMapper).selectFavoritePage(pageCaptor.capture(), userCaptor.capture());
        assertThat(pageCaptor.getValue().getCurrent()).isEqualTo(1);
        assertThat(pageCaptor.getValue().getSize()).isEqualTo(10);
        assertThat(userCaptor.getValue()).isEqualTo(FAVORITER_ID);
        verify(userMapper, never()).selectBatchIds(any());
        verifyNoInteractions(videoMapper, videoLikeMapper, videoCoinMapper);
    }

    @Test
    void listFavorites_should_keep_card_with_null_author_when_author_was_deleted() {
        FavoriteVideoRow row = row(100L, 99L, "作者已删除的视频");
        Page<FavoriteVideoRow> mapperPage = new Page<>(1, 10);
        mapperPage.setRecords(List.of(row));
        mapperPage.setTotal(1);
        when(videoFavoriteMapper.selectFavoritePage(any(), any())).thenReturn(mapperPage);
        when(userMapper.selectBatchIds(any())).thenReturn(List.of());

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(FAVORITER_ID);

            Result<PageVO<VideoCardVO>> result = service.listFavorites(new FavoriteListDTO());

            assertThat(result.getCode()).isZero();
            PageVO<VideoCardVO> page = result.getData();
            assertThat(page.getTotal()).isEqualTo(1);
            assertThat(page.getPages()).isEqualTo(1);
            assertThat(page.getRecords()).hasSize(1);
            VideoCardVO card = page.getRecords().get(0);
            assertThat(card.getId()).isEqualTo(100L);
            assertThat(card.getTitle()).isEqualTo("作者已删除的视频");
            assertThat(card.getAuthor()).isNull();
        }

        verify(userMapper).selectBatchIds(any());
        verifyNoInteractions(videoMapper, videoLikeMapper, videoCoinMapper);
    }

    private FavoriteVideoRow row(long videoId, long authorId, String title) {
        FavoriteVideoRow row = new FavoriteVideoRow();
        row.setVideoId(videoId);
        row.setAuthorId(authorId);
        row.setTitle(title);
        row.setCoverUrl("https://oss.example.com/cover-" + videoId + ".png");
        row.setDuration(60);
        row.setPlayCount(10);
        row.setDanmakuCount(2);
        row.setCreateTime(LocalDateTime.of(2026, 12, 20, 10, 0));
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
