package zsj;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibiliframework.config.AliyunOssProperties;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibilivideo.mapper.CategoryMapper;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.dto.VideoListDTO;
import zsj.bilibilivideo.pojo.entity.VideoEntity;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;
import zsj.bilibilivideo.service.impl.VideoServiceImpl;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SuppressWarnings({"unchecked", "rawtypes"})
class VideoSearchServiceTests {

    private static final long AUTHOR_ID = 1L;

    private VideoMapper videoMapper;
    private UserMapper userMapper;
    private CategoryMapper categoryMapper;
    private VideoServiceImpl service;

    @BeforeEach
    void setUp() {
        videoMapper = mock(VideoMapper.class);
        userMapper = mock(UserMapper.class);
        categoryMapper = mock(CategoryMapper.class);
        service = new VideoServiceImpl(videoMapper, userMapper, categoryMapper, new AliyunOssProperties());
    }

    @Test
    void list_should_search_title_or_description_with_trimmed_keyword_and_keep_filters() {
        Page<VideoEntity> page = new Page<>(1, 10);
        page.setRecords(List.of(video(100L, "猫咪日常", "记录家里的猫")));
        page.setTotal(1);
        when(videoMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class))).thenReturn(page);
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(author("测试作者")));

        VideoListDTO query = new VideoListDTO();
        query.setKeyword("  猫  ");
        query.setCategoryId(11);
        query.setUserId(AUTHOR_ID);
        query.setSort("hot");

        Result<PageVO<VideoCardVO>> result = service.list(query);

        assertThat(result.getCode()).isZero();
        assertThat(result.getData().getTotal()).isEqualTo(1);
        assertThat(result.getData().getRecords()).hasSize(1);
        VideoCardVO card = result.getData().getRecords().get(0);
        assertThat(card.getTitle()).isEqualTo("猫咪日常");
        assertThat(card.getAuthor().getNickname()).isEqualTo("测试作者");

        ArgumentCaptor<LambdaQueryWrapper<VideoEntity>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(videoMapper).selectPage(any(Page.class), captor.capture());
        LambdaQueryWrapper<VideoEntity> wrapper = captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertThat(sql)
                .contains("status =", "category_id =", "user_id =", "title LIKE", "OR description LIKE",
                        "ORDER BY play_count DESC");
        assertThat(wrapper.getParamNameValuePairs().values())
                .contains("%猫%", 1, 11);
    }

    @Test
    void list_should_not_add_keyword_condition_when_keyword_is_blank() {
        Page<VideoEntity> page = new Page<>(1, 10);
        page.setRecords(List.of(video(100L, "普通视频", "普通简介")));
        page.setTotal(1);
        when(videoMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class))).thenReturn(page);
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(author("测试作者")));

        VideoListDTO query = new VideoListDTO();
        query.setKeyword("   ");

        Result<PageVO<VideoCardVO>> result = service.list(query);

        assertThat(result.getCode()).isZero();
        assertThat(result.getData().getTotal()).isEqualTo(1);

        ArgumentCaptor<LambdaQueryWrapper<VideoEntity>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(videoMapper).selectPage(any(Page.class), captor.capture());
        LambdaQueryWrapper<VideoEntity> wrapper = captor.getValue();
        assertThat(wrapper.getSqlSegment())
                .contains("status =", "ORDER BY create_time DESC,id DESC")
                .doesNotContain("title LIKE", "description LIKE");
        assertThat(wrapper.getParamNameValuePairs().values()).doesNotContain("%", "%猫%");
    }

    @Test
    void list_should_return_empty_page_when_keyword_matches_nothing() {
        Page<VideoEntity> page = new Page<>(1, 10);
        page.setRecords(List.of());
        page.setTotal(0);
        when(videoMapper.selectPage(any(Page.class), any(LambdaQueryWrapper.class))).thenReturn(page);

        VideoListDTO query = new VideoListDTO();
        query.setKeyword("不存在的关键词");

        Result<PageVO<VideoCardVO>> result = service.list(query);

        assertThat(result.getCode()).isZero();
        assertThat(result.getData().getTotal()).isZero();
        assertThat(result.getData().getRecords()).isEmpty();
        verify(userMapper, never()).selectBatchIds(any());

        ArgumentCaptor<LambdaQueryWrapper<VideoEntity>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(videoMapper).selectPage(any(Page.class), captor.capture());
        LambdaQueryWrapper<VideoEntity> wrapper = captor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("title LIKE", "OR description LIKE");
        assertThat(wrapper.getParamNameValuePairs().values()).contains("%不存在的关键词%");
    }

    private VideoEntity video(long id, String title, String description) {
        VideoEntity video = new VideoEntity();
        video.setId(id);
        video.setUserId(AUTHOR_ID);
        video.setTitle(title);
        video.setDescription(description);
        video.setCoverUrl("https://oss.example.com/cover.png");
        video.setDuration(60);
        video.setPlayCount(10);
        video.setDanmakuCount(2);
        video.setCreateTime(LocalDateTime.of(2026, 12, 21, 20, 0));
        video.setStatus(1);
        return video;
    }

    private UserEntity author(String nickname) {
        UserEntity user = new UserEntity();
        user.setId(AUTHOR_ID);
        user.setNickname(nickname);
        return user;
    }
}
