package zsj.bilibilivideo.service.impl;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
import zsj.bilibilivideo.pojo.dto.VideoUpdateDTO;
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

    private final VideoMapper videoMapper;
    private final UserMapper userMapper;
    private final CategoryMapper categoryMapper;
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

        //执行sql语句把数据都放到List列表中
        List<CategoryEntity> categories = categoryMapper.selectList(wrapper);
        if (categories.isEmpty()) {
            return Collections.emptyList();
        }

        // 2. 转 VO 并按 id 建索引
        //创建一个map
        Map<Integer, categoryVO> voMap = new HashMap<>(categories.size());
        for (CategoryEntity category : categories) {
            categoryVO vo = new categoryVO();
            vo.setId(category.getId());
            vo.setName(category.getName());
            voMap.put(category.getId(), vo); //把所有vo都放到map键值对中，第二次循环在排列
        }

        // 3. 第二遍组树：parentId = 0 进根列表，否则挂到父节点下
        List<categoryVO> roots = new ArrayList<>();//创建父列表集合
        for (CategoryEntity category : categories) {

            //获取循环对应的数据
            categoryVO vo = voMap.get(category.getId());

            Integer parentId = category.getParentId();
            //判断是否父id为0，是的话放到roots根节点集合中
            if (parentId == null || parentId == 0) {
                roots.add(vo);
                continue;
            }

            //上面判断不是一级分类的话，就寻找他的父id对应的vo
            categoryVO parent = voMap.get(parentId);
            if (parent == null) {
                // 父分区停用或数据异常，直接跳过，不影响其他分区
                log.warn("分区 {} 的父分区 {} 不存在或已停用，已跳过", category.getId(), parentId);
                continue;
            }
            //找到对应的一级分类后，添加到children[]中
            parent.getChildren().add(vo);
        }

        return roots;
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
        validateLeafCategory(dto.getCategoryId());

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
        String keyword = query.getKeyword() == null ? "" : query.getKeyword().trim();

        // 2. 分页参数
        Page<VideoEntity> pageParam = new Page<>(query.getPage(), query.getSize());

        // 3. 查询条件
        LambdaQueryWrapper<VideoEntity> wrapper = new LambdaQueryWrapper<VideoEntity>()
                .eq(VideoEntity::getStatus, 1)
                .eq(query.getCategoryId() != null, VideoEntity::getCategoryId, query.getCategoryId())
                .eq(query.getUserId() != null, VideoEntity::getUserId, query.getUserId());

        // 关键词同时匹配标题和简介；使用参数绑定，不拼接 SQL
        if (!keyword.isEmpty()) {
            wrapper.and(w -> w.like(VideoEntity::getTitle, keyword)
                    .or()
                    .like(VideoEntity::getDescription, keyword));
        }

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

        // 4. 查分区名和作者，组装详情
        return Result.ok(toDetailVO(video));
    }

    /**
     * 获取自己的视频编辑信息，不增加播放量。
     */
    @Override
    public Result<VideoDetailVO> getForEdit(Long id) {
        VideoEntity video = requireOwnedVideo(id);
        return Result.ok(toDetailVO(video));
    }

    /**
     * 编辑自己的视频。
     *
     * <p>只更新标题、封面、简介和分区；视频地址、时长、作者、状态和计数保持不变。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<VideoDetailVO> update(Long id, VideoUpdateDTO dto) {
        requireOwnedVideo(id);
        validateLeafCategory(dto.getCategoryId());
        checkOssUrl(dto.getCoverUrl(), "封面");

        Long userId = StpUtil.getLoginIdAsLong();
        int updated = videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, id)
                        .eq(VideoEntity::getUserId, userId)
                        .set(VideoEntity::getTitle, dto.getTitle())
                        .set(VideoEntity::getCoverUrl, dto.getCoverUrl())
                        .set(VideoEntity::getDescription,
                                dto.getDescription() == null ? "" : dto.getDescription())
                        .set(VideoEntity::getCategoryId, dto.getCategoryId()));
        if (updated == 0) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }

        VideoEntity latest = videoMapper.selectById(id);
        if (latest == null) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }

        log.info("编辑视频成功，videoId={}, userId={}", id, userId);
        return Result.ok(toDetailVO(latest));
    }

    /**
     * 删除自己的视频（逻辑删除）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> delete(Long id) {
        // 1. 查视频，逻辑删除的记录由 @TableLogic 自动过滤
        VideoEntity video = videoMapper.selectById(id);
        if (video == null) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }

        // 2. 只有投稿人本人可以删除
        Long userId = StpUtil.getLoginIdAsLong();
        if (!userId.equals(video.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        // 3. 逻辑删除：@TableLogic 会生成 UPDATE ... SET deleted = 1
        if (videoMapper.deleteById(id) == 0) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }

        log.info("删除视频成功，videoId={}, userId={}", id, userId);
        return Result.ok();
    }

    /**
     * 校验分区存在、启用且为叶子分区。
     */
    private void validateLeafCategory(Integer categoryId) {
        CategoryEntity category = categoryMapper.selectById(categoryId);
        if (category == null || category.getStatus() == null || category.getStatus() != 1) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND, "分区不存在或已停用");
        }
        Long childCount = categoryMapper.selectCount(
                new LambdaQueryWrapper<CategoryEntity>()
                        .eq(CategoryEntity::getParentId, categoryId));
        if (childCount > 0) {
            throw new BusinessException(ResultCode.CATEGORY_NOT_FOUND, "只能选择子分区");
        }
    }

    /**
     * 校验视频存在且当前登录用户是作者，返回视频实体。
     */
    private VideoEntity requireOwnedVideo(Long id) {
        VideoEntity video = videoMapper.selectById(id);
        if (video == null) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }
        Long userId = StpUtil.getLoginIdAsLong();
        if (!userId.equals(video.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }
        return video;
    }

    /**
     * 视频实体转详情 VO，查询分区名和作者；分区/作者不存在时降级。
     */
    private VideoDetailVO toDetailVO(VideoEntity video) {
        // 查分区名，分区被删时降级为空串
        CategoryEntity category = categoryMapper.selectById(video.getCategoryId());

        // 查作者，用户被删时 author 为 null
        UserEntity author = userMapper.selectById(video.getUserId());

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
        return vo;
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

    /**
     * 视频实体 + 作者实体转列表卡片 VO。
     *
     * <p>列表接口只返回卡片需要的字段，不返回 videoUrl、description 等详情字段；
     * 作者由调用方批量查好后传入，作者不存在时 author 为 null，不影响卡片其他字段。</p>
     *
     * @param video  视频实体
     * @param author 作者实体，可能为 null（用户被删除）
     * @return 列表卡片
     */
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

    /**
     * 用户实体转作者简要信息，只保留 id、昵称、头像。
     *
     * <p>用于列表卡片的 author 字段，避免把签名、性别、等级等完整资料带到列表里；
     * 用户不存在时返回 null，前端按 null 展示默认头像。</p>
     *
     * @param user 用户实体，可能为 null
     * @return 作者简要信息，入参为 null 时返回 null
     */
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
