package zsj;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliframework.config.AliyunOssProperties;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibilivideo.mapper.CategoryMapper;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.dto.VideoUpdateDTO;
import zsj.bilibilivideo.pojo.entity.CategoryEntity;
import zsj.bilibilivideo.pojo.entity.VideoEntity;
import zsj.bilibilivideo.pojo.vo.VideoDetailVO;
import zsj.bilibilivideo.service.impl.VideoServiceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class VideoEditServiceTests {

    private static final long VIDEO_ID = 100L;
    private static final long OWNER_ID = 1L;
    private static final long OTHER_USER_ID = 2L;
    private static final int OLD_CATEGORY_ID = 11;
    private static final int NEW_CATEGORY_ID = 12;
    private static final String OSS_DOMAIN = "https://oss.example.com";

    private VideoMapper videoMapper;
    private UserMapper userMapper;
    private CategoryMapper categoryMapper;
    private VideoServiceImpl service;

    @BeforeEach
    void setUp() {
        videoMapper = mock(VideoMapper.class);
        userMapper = mock(UserMapper.class);
        categoryMapper = mock(CategoryMapper.class);
        AliyunOssProperties ossProperties = new AliyunOssProperties();
        ossProperties.setPublicDomain(OSS_DOMAIN);
        service = new VideoServiceImpl(videoMapper, userMapper, categoryMapper, ossProperties);

        when(categoryMapper.selectCount(any())).thenReturn(0L);
        when(userMapper.selectById(OWNER_ID)).thenReturn(author(OWNER_ID, "作者"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void update_should_update_only_editable_fields_for_owner() {
        VideoEntity oldVideo = video(OWNER_ID, "旧标题", OSS_DOMAIN + "/old-cover.png", "旧简介", OLD_CATEGORY_ID);
        VideoEntity latest = video(OWNER_ID, "新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID);
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(oldVideo, latest);
        when(categoryMapper.selectById(OLD_CATEGORY_ID)).thenReturn(category(OLD_CATEGORY_ID, "动画", 1));
        when(categoryMapper.selectById(NEW_CATEGORY_ID)).thenReturn(category(NEW_CATEGORY_ID, "游戏", 1));
        when(videoMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);

        VideoUpdateDTO dto = updateDto("新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);

            Result<VideoDetailVO> result = service.update(VIDEO_ID, dto);

            assertThat(result.getCode()).isZero();
            VideoDetailVO vo = result.getData();
            assertThat(vo.getTitle()).isEqualTo("新标题");
            assertThat(vo.getCoverUrl()).isEqualTo(OSS_DOMAIN + "/new-cover.png");
            assertThat(vo.getDescription()).isEqualTo("新简介");
            assertThat(vo.getCategoryId()).isEqualTo(NEW_CATEGORY_ID);
            assertThat(vo.getCategoryName()).isEqualTo("游戏");
            // 不在 DTO 中的字段保持原值
            assertThat(vo.getVideoUrl()).isEqualTo(OSS_DOMAIN + "/video.mp4");
            assertThat(vo.getDuration()).isEqualTo(60);
            assertThat(vo.getPlayCount()).isEqualTo(5);
            assertThat(vo.getLikeCount()).isEqualTo(4);
            assertThat(vo.getCommentCount()).isEqualTo(2);
            assertThat(vo.getDanmakuCount()).isEqualTo(3);
            assertThat(vo.getCoinCount()).isEqualTo(1);
            assertThat(vo.getFavoriteCount()).isEqualTo(6);
        }

        ArgumentCaptor<LambdaUpdateWrapper<VideoEntity>> captor =
                ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(videoMapper).update(isNull(), captor.capture());
        verify(videoMapper, never()).updateById(any(VideoEntity.class));
        LambdaUpdateWrapper<VideoEntity> wrapper = captor.getValue();
        String sqlSet = wrapper.getSqlSet();
        assertThat(sqlSet)
                .contains("title=", "cover_url=", "description=", "category_id=")
                .doesNotContain("play_count", "like_count", "comment_count", "danmaku_count",
                        "coin_count", "favorite_count", "video_url", "duration", "status");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains("新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID);
    }

    @Test
    void update_should_reject_non_owner_without_touching_database() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(video(OTHER_USER_ID, "别人的视频", OSS_DOMAIN + "/cover.png", "", OLD_CATEGORY_ID));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            assertBusinessError(ResultCode.FORBIDDEN, () -> service.update(VIDEO_ID,
                    updateDto("新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID)));
        }

        verify(videoMapper, never()).update(any(), any());
        verify(videoMapper, never()).updateById(any(VideoEntity.class));
    }

    @Test
    void update_should_reject_missing_video() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(null);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            assertBusinessError(ResultCode.VIDEO_NOT_FOUND, () -> service.update(VIDEO_ID,
                    updateDto("新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID)));
        }

        verify(videoMapper, never()).update(any(), any());
    }

    @Test
    void update_should_reject_invalid_category() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(video(OWNER_ID, "旧标题", OSS_DOMAIN + "/cover.png", "", OLD_CATEGORY_ID));
        when(categoryMapper.selectById(NEW_CATEGORY_ID)).thenReturn(category(NEW_CATEGORY_ID, "父分区", 1));
        when(categoryMapper.selectCount(any())).thenReturn(1L);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            assertBusinessError(ResultCode.CATEGORY_NOT_FOUND, () -> service.update(VIDEO_ID,
                    updateDto("新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID)));
        }

        verify(videoMapper, never()).update(any(), any());
    }

    @Test
    void update_should_reject_foreign_cover_url() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(video(OWNER_ID, "旧标题", OSS_DOMAIN + "/cover.png", "", OLD_CATEGORY_ID));
        when(categoryMapper.selectById(NEW_CATEGORY_ID)).thenReturn(category(NEW_CATEGORY_ID, "游戏", 1));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            assertBusinessError(ResultCode.PARAM_ERROR, () -> service.update(VIDEO_ID,
                    updateDto("新标题", "https://evil.example.com/cover.png", "新简介", NEW_CATEGORY_ID)));
        }

        verify(videoMapper, never()).update(any(), any());
    }

    @Test
    void update_should_treat_zero_affected_rows_as_not_found() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(video(OWNER_ID, "旧标题", OSS_DOMAIN + "/cover.png", "", OLD_CATEGORY_ID));
        when(categoryMapper.selectById(NEW_CATEGORY_ID)).thenReturn(category(NEW_CATEGORY_ID, "游戏", 1));
        when(videoMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(0);

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            assertBusinessError(ResultCode.VIDEO_NOT_FOUND, () -> service.update(VIDEO_ID,
                    updateDto("新标题", OSS_DOMAIN + "/new-cover.png", "新简介", NEW_CATEGORY_ID)));
        }
    }

    @Test
    void getForEdit_should_return_detail_without_incrementing_play_count() {
        VideoEntity existing = video(OWNER_ID, "当前标题", OSS_DOMAIN + "/cover.png", "当前简介", OLD_CATEGORY_ID);
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(existing);
        when(categoryMapper.selectById(OLD_CATEGORY_ID)).thenReturn(category(OLD_CATEGORY_ID, "动画", 1));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            Result<VideoDetailVO> result = service.getForEdit(VIDEO_ID);

            assertThat(result.getCode()).isZero();
            assertThat(result.getData().getTitle()).isEqualTo("当前标题");
            assertThat(result.getData().getCategoryName()).isEqualTo("动画");
            assertThat(result.getData().getPlayCount()).isEqualTo(5);
        }

        verify(videoMapper, never()).update(any(), any());
    }

    @Test
    void getForEdit_should_reject_non_owner() {
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(video(OTHER_USER_ID, "别人的视频", OSS_DOMAIN + "/cover.png", "", OLD_CATEGORY_ID));

        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(OWNER_ID);
            assertBusinessError(ResultCode.FORBIDDEN, () -> service.getForEdit(VIDEO_ID));
        }
    }

    @Test
    void detail_should_still_increment_play_count_once() {
        VideoEntity existing = video(OWNER_ID, "标题", OSS_DOMAIN + "/cover.png", "简介", OLD_CATEGORY_ID);
        VideoEntity afterPlay = video(OWNER_ID, "标题", OSS_DOMAIN + "/cover.png", "简介", OLD_CATEGORY_ID);
        afterPlay.setPlayCount(6);
        when(videoMapper.selectById(VIDEO_ID)).thenReturn(existing, afterPlay);
        when(categoryMapper.selectById(OLD_CATEGORY_ID)).thenReturn(category(OLD_CATEGORY_ID, "动画", 1));

        Result<VideoDetailVO> result = service.detail(VIDEO_ID);

        assertThat(result.getCode()).isZero();
        assertThat(result.getData().getPlayCount()).isEqualTo(6);
        verify(videoMapper).update(isNull(), any(LambdaUpdateWrapper.class));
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

    private VideoUpdateDTO updateDto(String title, String coverUrl, String description, Integer categoryId) {
        VideoUpdateDTO dto = new VideoUpdateDTO();
        dto.setTitle(title);
        dto.setCoverUrl(coverUrl);
        dto.setDescription(description);
        dto.setCategoryId(categoryId);
        return dto;
    }

    private VideoEntity video(long userId, String title, String coverUrl, String description, int categoryId) {
        VideoEntity video = new VideoEntity();
        video.setId(VIDEO_ID);
        video.setUserId(userId);
        video.setCategoryId(categoryId);
        video.setTitle(title);
        video.setCoverUrl(coverUrl);
        video.setVideoUrl(OSS_DOMAIN + "/video.mp4");
        video.setDescription(description);
        video.setDuration(60);
        video.setPlayCount(5);
        video.setDanmakuCount(3);
        video.setCommentCount(2);
        video.setLikeCount(4);
        video.setCoinCount(1);
        video.setFavoriteCount(6);
        video.setStatus(1);
        return video;
    }

    private CategoryEntity category(int id, String name, int status) {
        CategoryEntity category = new CategoryEntity();
        category.setId(id);
        category.setName(name);
        category.setStatus(status);
        return category;
    }

    private UserEntity author(long id, String nickname) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setNickname(nickname);
        return user;
    }
}
