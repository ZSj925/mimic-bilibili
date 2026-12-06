package zsj.bilibilivideo.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import zsj.bilibilicommon.exception.BusinessException;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilicommon.result.ResultCode;
import zsj.bilibiliframework.config.AliyunOssProperties;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibiliuser.pojo.vo.UserVO;
import zsj.bilibilivideo.mapper.CategoryMapper;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.dto.VideoCreateDTO;
import zsj.bilibilivideo.pojo.dto.VideoListDTO;
import zsj.bilibilivideo.pojo.entity.CategoryEntity;
import zsj.bilibilivideo.pojo.entity.VideoEntity;
import zsj.bilibilivideo.pojo.vo.UserBriefVO;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;
import zsj.bilibilivideo.pojo.vo.VideoDetailVO;
import zsj.bilibilivideo.pojo.vo.VideoIdVO;
import zsj.bilibilivideo.pojo.vo.categoryVO;
import zsj.bilibilivideo.service.VideoService;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
public class VideoServiceImpl implements VideoService {

    private VideoMapper videoMapper;
    private UserMapper userMapper;
    private CategoryMapper categoryMapper;
    private final AliyunOssProperties ossProperties;

    public VideoServiceImpl(VideoMapper videoMapper, UserMapper userMapper, CategoryMapper categoryMapper,
                            AliyunOssProperties ossProperties) {
        this.videoMapper = videoMapper;
        this.userMapper = userMapper;
        this.categoryMapper = categoryMapper;
        this.ossProperties = ossProperties;
    }

    /**
     * 分区列表
     *
     * @return
     */
    @Override
    public List<categoryVO> categoryList() {
        // 1. 一次查出所有启用的分区，按 sort 升序、id 升序保证顺序稳定
        LambdaQueryWrapper<CategoryEntity> wrapper = new LambdaQueryWrapper<CategoryEntity>()
                .eq(CategoryEntity::getStatus, 1)
                .orderByAsc(CategoryEntity::getSort)
                .orderByAsc(CategoryEntity::getId);

        List<CategoryEntity> categories = categoryMapper.selectList(wrapper);
        if (categories.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. 转 VO 并按 id 建索引
        Map<Integer, categoryVO> voMap = new HashMap<>(categories.size());
        for (CategoryEntity category : categories) {
            categoryVO vo = new categoryVO();
            vo.setId(category.getId());
            vo.setName(category.getName());
            voMap.put(category.getId(), vo);
        }

        // 3. 第二遍组树：parentId = 0 进根列表，否则挂到父节点下
        List<categoryVO> roots = new ArrayList<>();
        for (CategoryEntity category : categories) {
            categoryVO vo = voMap.get(category.getId());
            Integer parentId = category.getParentId();
            if (parentId == null || parentId == 0) {
                roots.add(vo);
                continue;
            }
            categoryVO parent = voMap.get(parentId);
            if (parent == null) {
                // 父分区停用或数据异常，直接跳过，不影响其他分区
                log.warn("分区 {} 的父分区 {} 不存在或已停用，已跳过", category.getId(), parentId);
                continue;
            }
            parent.getChildren().add(vo);
        }

        return roots;
    }

    /**
     * 视频列表（分页查询）
     *
     * @param query
     * @return
     */
    @Override
    public Result<PageVO<VideoCardVO>> list(VideoListDTO query) {

        // 1. 参数兜底
        String sort = (query.getSort() == null || query.getSort().isBlank())
                ? "new" : query.getSort();

        // 2. 分页参数
        Page<VideoEntity> pageParam = new Page<>(query.getPage(), query.getSize());

        // 3. 查询条件
        LambdaQueryWrapper<VideoEntity> wrapper = new LambdaQueryWrapper<VideoEntity>()
                .eq(VideoEntity::getStatus, 1)
                .eq(query.getCategoryId() != null, VideoEntity::getCategoryId, query.getCategoryId())
                .eq(query.getUserId() != null, VideoEntity::getUserId, query.getUserId());

        if ("hot".equals(sort)) {
            wrapper.orderByDesc(VideoEntity::getPlayCount)
                    .orderByDesc(VideoEntity::getCreateTime);
        } else {
            wrapper.orderByDesc(VideoEntity::getCreateTime)
                    .orderByDesc(VideoEntity::getId);
        }

        // 4. 分页查询
        Page<VideoEntity> result = videoMapper.selectPage(pageParam, wrapper);
        List<VideoEntity> videos = result.getRecords();
        if (videos.isEmpty()) {
            return Result.ok(PageVO.of(Collections.emptyList(),
                    result.getTotal(), result.getCurrent(), result.getSize()));
        }

        // 5. 批量查作者
        Set<Long> userIds = videos.stream()
                .map(VideoEntity::getUserId)
                .collect(Collectors.toSet());
        Map<Long, UserEntity> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, Function.identity()));

        // 6. 组装
        List<VideoCardVO> records = videos.stream()
                .map(video -> toCard(video, userMap.get(video.getUserId())))
                .toList();

        return Result.ok(PageVO.of(records, result.getTotal(),
                result.getCurrent(), result.getSize()));

    }


    /**
     * 投稿
     *
     * @param dto 投稿参数
     * @return 新视频 ID
     */
    @Override
    public Result<VideoIdVO> create(VideoCreateDTO dto) {
        // 1. 校验分区：必须存在、启用、且是叶子分区
        CategoryEntity category = categoryMapper.selectById(dto.getCategoryId());
        if (category == null || category.getStatus() == null || category.getStatus() != 1) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND, "分区不存在或已停用");
        }
        Long childCount = categoryMapper.selectCount(
                new LambdaQueryWrapper<CategoryEntity>()
                        .eq(CategoryEntity::getParentId, dto.getCategoryId()));
        if (childCount > 0) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND, "只能选择子分区");
        }

        // 2. 校验 URL 属于当前 OSS 域名，防止提交任意外链
        checkOssUrl(dto.getCoverUrl(), "封面");
        checkOssUrl(dto.getVideoUrl(), "视频");

        // 3. 组装实体，userId 从 token 取，计数初始化为 0
        VideoEntity entity = new VideoEntity();
        entity.setUserId(StpUtil.getLoginIdAsLong());
        entity.setCategoryId(dto.getCategoryId());
        entity.setTitle(dto.getTitle());
        entity.setCoverUrl(dto.getCoverUrl());
        entity.setVideoUrl(dto.getVideoUrl());
        entity.setDescription(dto.getDescription() == null ? "" : dto.getDescription());
        entity.setDuration(dto.getDuration());
        entity.setPlayCount(0);
        entity.setDanmakuCount(0);
        entity.setCommentCount(0);
        entity.setLikeCount(0);
        entity.setCoinCount(0);
        entity.setFavoriteCount(0);
        // 新稿件直接发布，不做审核
        entity.setStatus(1);

        // 4. 插入，主键由 MyBatis-Plus 雪花算法生成
        videoMapper.insert(entity);

        log.info("投稿成功，videoId={}, userId={}", entity.getId(), entity.getUserId());

        // 5. 返回新视频 ID
        VideoIdVO vo = new VideoIdVO();
        vo.setId(entity.getId());
        return Result.ok(vo);
    }

    /**
     * 校验 URL 必须以配置的 OSS 公共域名开头。
     *
     * @param url   待校验的 URL
     * @param label 字段中文名，用于错误提示
     */
    private void checkOssUrl(String url, String label) {
        String domain = ossProperties.getPublicDomain();
        if (domain == null || domain.isBlank() || !url.startsWith(trimSlash(domain))) {
            throw new BusinessException(ResultCode.PARAM_ERROR,
                    label + "地址必须是本站 OSS 上传返回的地址");
        }
    }

    /**
     * 去掉字符串末尾的 /，避免域名末尾带斜杠时误判。
     */
    private String trimSlash(String value) {
        String v = value.trim();
        while (v.endsWith("/")) {
            v = v.substring(0, v.length() - 1);
        }
        return v;
    }

    /**
     * 视频详情，同时播放量 +1
     *
     * @param id 视频 ID
     * @return 视频详情
     */
    @Override
    public Result<VideoDetailVO> detail(Long id) {
        // 1. 查视频，逻辑删除的记录由 @TableLogic 自动过滤
        VideoEntity video = videoMapper.selectById(id);
        if (video == null || video.getStatus() == null || video.getStatus() != 1) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }

        // 2. 播放量 +1：直接 update，避免并发下读改写丢失
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, id)
                        .setSql("play_count = play_count + 1"));

        // 3. 重新查一次，保证返回值包含本次 +1
        video = videoMapper.selectById(id);

        // 4. 查分区名，分区被删时降级为空串
        CategoryEntity category = categoryMapper.selectById(video.getCategoryId());

        // 5. 查作者，用户被删时 author 为 null
        UserEntity author = userMapper.selectById(video.getUserId());

        // 6. 组装
        VideoDetailVO vo = new VideoDetailVO();
        vo.setId(video.getId());
        vo.setTitle(video.getTitle());
        vo.setCoverUrl(video.getCoverUrl());
        vo.setVideoUrl(video.getVideoUrl());
        vo.setDescription(video.getDescription());
        vo.setDuration(video.getDuration());
        vo.setCategoryId(video.getCategoryId());
        vo.setCategoryName(category == null ? "" : category.getName());
        vo.setPlayCount(video.getPlayCount());
        vo.setDanmakuCount(video.getDanmakuCount());
        vo.setCommentCount(video.getCommentCount());
        vo.setLikeCount(video.getLikeCount());
        vo.setCoinCount(video.getCoinCount());
        vo.setFavoriteCount(video.getFavoriteCount());
        vo.setCreateTime(video.getCreateTime());
        vo.setAuthor(toUserVO(author));

        return Result.ok(vo);
    }

    /**
     * 实体转完整用户资料，作者不存在时返回 null。
     */
    private UserVO toUserVO(UserEntity user) {
        if (user == null) {
            return null;
        }
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        vo.setSignature(user.getSignature());
        vo.setGender(user.getGender());
        vo.setLevel(user.getLevel());
        vo.setCreateTime(user.getCreateTime());
        return vo;
    }

    private VideoCardVO toCard(VideoEntity video, UserEntity author) {
        VideoCardVO vo = new VideoCardVO();
        vo.setId(video.getId());
        vo.setTitle(video.getTitle());
        vo.setCoverUrl(video.getCoverUrl());
        vo.setDuration(video.getDuration());
        vo.setPlayCount(video.getPlayCount());
        vo.setDanmakuCount(video.getDanmakuCount());
        vo.setCreateTime(video.getCreateTime());
        vo.setAuthor(toUserBrief(author));
        return vo;
    }

    private UserBriefVO toUserBrief(UserEntity user) {
        if (user == null) {
            return null;
        }
        UserBriefVO vo = new UserBriefVO();
        vo.setId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatar(user.getAvatar());
        return vo;
    }
}
