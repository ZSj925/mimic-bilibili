package zsj;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import zsj.bilibilcomment.service.CommentService;
import zsj.bilibildanmaku.service.DanmakuService;
import zsj.bilibiliuser.service.UserService;
import zsj.bilibilivideo.service.VideoService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class GuestAccessTests {
    @Autowired
    private MockMvc mvc;
    // 避免访问真实数据或触发详情接口的播放量更新。
    @MockitoBean private VideoService videos;
    @MockitoBean private CommentService comments;
    @MockitoBean private DanmakuService danmaku;
    @MockitoBean private UserService users;

    @ParameterizedTest
    @ValueSource(strings = {"/categories", "/videos", "/videos/1", "/videos/1/comments",
            "/videos/1/danmaku", "/users/1"})
    void should_allow_public_reads(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/users/me", "/users/me/favorites", "/users/me/history",
            "/videos/1/interaction", "/videos/1/edit"})
    void should_protect_private_data(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40100));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/videos", "/videos/1/comments", "/videos/1/danmaku", "/videos/1/like", "/upload"})
    void should_require_login_for_writes(String path) throws Exception {
        mvc.perform(post(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40100));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/videos/1", "/videos/1/progress"})
    void should_require_login_for_video_updates(String path) throws Exception {
        mvc.perform(put(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40100));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/videos/1/comments/2", "/videos/1/danmaku/2", "/videos/1/favorite",
            "/users/me/history/1", "/users/me/history"})
    void should_require_login_for_deletions(String path) throws Exception {
        mvc.perform(delete(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value(40100));
    }
}
