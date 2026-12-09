package zsj.bilibilcomment.service.impl;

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
import zsj.bilibilcomment.mapper.CommentMapper;
import zsj.bilibilcomment.pojo.dto.CommentCreateDTO;
import zsj.bilibilcomment.pojo.dto.CommentQueryDTO;
import zsj.bilibilcomment.pojo.entity.CommentEntity;
import zsj.bilibilcomment.pojo.vo.CommentCreateVO;
import zsj.bilibilcomment.pojo.vo.CommentReplyVO;
import zsj.bilibilcomment.pojo.vo.CommentVO;
import zsj.bilibilcomment.service.CommentService;
import zsj.bilibiliuser.mapper.UserMapper;
import zsj.bilibiliuser.pojo.entity.UserEntity;
import zsj.bilibilivideo.mapper.VideoMapper;
import zsj.bilibilivideo.pojo.entity.VideoEntity;
import zsj.bilibilivideo.pojo.vo.UserBriefVO;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 评论服务实现：列表、发表、删除。
 *
 * <p>两级结构：{@code parentId = 0} 为一级评论。计数用原子 SQL 更新，不做「先查后写」。</p>
 */
@Slf4j
@Service
public class CommentServiceImpl implements CommentService {

    /**
     * 评论正常状态
     */
    private static final int STATUS_NORMAL = 1;

    /**
     * 一级评论的 parentId 约定值
     */
    private static final long ROOT_PARENT_ID = 0L;

    private final CommentMapper commentMapper;
    private final VideoMapper videoMapper;
    private final UserMapper userMapper;

    public CommentServiceImpl(CommentMapper commentMapper, VideoMapper videoMapper, UserMapper userMapper) {
        this.commentMapper = commentMapper;
        this.videoMapper = videoMapper;
        this.userMapper = userMapper;
    }

    @Override
    public Result<PageVO<CommentVO>> list(Long videoId, CommentQueryDTO query) {
        // 1. 视频必须存在且已发布
        checkVideo(videoId);

        // 2. 分页查一级评论
        Page<CommentEntity> pageParam = new Page<>(query.getPage(), query.getSize());
        LambdaQueryWrapper<CommentEntity> wrapper = new LambdaQueryWrapper<CommentEntity>()
                .eq(CommentEntity::getVideoId, videoId)
                .eq(CommentEntity::getParentId, ROOT_PARENT_ID)
                .eq(CommentEntity::getStatus, STATUS_NORMAL);

        if ("hot".equals(query.getSort())) {
            wrapper.orderByDesc(CommentEntity::getLikeCount)
                    .orderByDesc(CommentEntity::getCreateTime);
        } else {
            wrapper.orderByDesc(CommentEntity::getCreateTime)
                    .orderByDesc(CommentEntity::getId);
        }

        Page<CommentEntity> result = commentMapper.selectPage(pageParam, wrapper);
        List<CommentEntity> roots = result.getRecords();
        if (roots.isEmpty()) {
            return Result.ok(PageVO.of(Collections.emptyList(),
                    result.getTotal(), result.getCurrent(), result.getSize()));
        }

        // 3. 批量查内联回复：一次查出当页所有一级评论的回复，再在内存里按父 ID 分组截断
        List<Long> rootIds = roots.stream().map(CommentEntity::getId).toList();
        Map<Long, List<CommentEntity>> replyMap = loadReplies(rootIds, query.getReplyLimit());

        // 4. 收集所有需要查作者的用户 ID（一级评论作者 + 回复作者 + 被回复者）
        Set<Long> userIds = new HashSet<>();
        roots.forEach(c -> userIds.add(c.getUserId()));
        replyMap.values().forEach(list -> list.forEach(r -> {
            userIds.add(r.getUserId());
            if (r.getReplyToUserId() != null) {
                userIds.add(r.getReplyToUserId());
            }
        }));

        Map<Long, UserEntity> userMap = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(UserEntity::getId, Function.identity()));

        // 5. 组装
        List<CommentVO> records = roots.stream()
                .map(root -> toCommentVO(root, replyMap.getOrDefault(root.getId(), List.of()), userMap))
                .toList();

        return Result.ok(PageVO.of(records, result.getTotal(),
                result.getCurrent(), result.getSize()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<CommentCreateVO> create(Long videoId, CommentCreateDTO dto) {
        // 1. 视频必须存在且已发布
        checkVideo(videoId);

        Long userId = StpUtil.getLoginIdAsLong();
        Long parentId = dto.getParentId() == null ? ROOT_PARENT_ID : dto.getParentId();

        CommentEntity parent = null;
        if (parentId != ROOT_PARENT_ID) {
            // 2. 回复：校验父评论存在、正常、属于同一视频
            parent = commentMapper.selectById(parentId);
            if (parent == null || !videoId.equals(parent.getVideoId())
                    || parent.getStatus() == null || parent.getStatus() != STATUS_NORMAL) {
                throw new BusinessException(ResultCode.COMMENT_NOT_FOUND);
            }
            // 3. 只支持两级：父评论本身必须是 一级评论
            if (parent.getParentId() != null && parent.getParentId() != ROOT_PARENT_ID) {
                throw new BusinessException(ResultCode.COMMENT_REPLY_LIMIT);
            }
        }

        // 4. 组装实体，直接发布
        CommentEntity entity = new CommentEntity();
        entity.setVideoId(videoId);
        entity.setUserId(userId);
        entity.setParentId(parentId);
        entity.setContent(dto.getContent().trim());
        entity.setLikeCount(0);
        entity.setReplyCount(0);
        entity.setStatus(STATUS_NORMAL);

        if (parent != null) {
            // 回复：被回复者默认取父评论作者
            entity.setReplyToUserId(dto.getReplyToUserId() == null
                    ? parent.getUserId() : dto.getReplyToUserId());
        }

        commentMapper.insert(entity);

        // 5. 视频评论数原子 +1
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("comment_count = comment_count + 1"));

        // 6. 回复时父评论 reply_count 原子 +1
        if (parent != null) {
            commentMapper.update(null,
                    new LambdaUpdateWrapper<CommentEntity>()
                            .eq(CommentEntity::getId, parentId)
                            .setSql("reply_count = reply_count + 1"));
        }

        log.info("发表评论成功，commentId={}, videoId={}, userId={}, parentId={}",
                entity.getId(), videoId, userId, parentId);

        // 7. 组装返回
        VideoEntity latest = videoMapper.selectById(videoId);
        CommentCreateVO vo = new CommentCreateVO();
        vo.setId(entity.getId());
        vo.setCommentCount(latest.getCommentCount());
        return Result.ok(vo);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result<Void> delete(Long videoId, Long commentId) {
        // 1. 查评论，逻辑删除的记录由 @TableLogic 自动过滤
        CommentEntity entity = commentMapper.selectById(commentId);
        if (entity == null || !videoId.equals(entity.getVideoId())) {
            throw new BusinessException(ResultCode.COMMENT_NOT_FOUND);
        }

        // 2. 只能删自己的评论
        Long userId = StpUtil.getLoginIdAsLong();
        if (!userId.equals(entity.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        // 3. 逻辑删除
        commentMapper.deleteById(commentId);

        // 4. 视频评论数原子 -1，GREATEST 防止减为负数
        videoMapper.update(null,
                new LambdaUpdateWrapper<VideoEntity>()
                        .eq(VideoEntity::getId, videoId)
                        .setSql("comment_count = GREATEST(comment_count - 1, 0)"));

        // 5. 删除的是回复时，父评论 reply_count 原子 -1
        Long parentId = entity.getParentId();
        if (parentId != null && parentId != ROOT_PARENT_ID) {
            commentMapper.update(null,
                    new LambdaUpdateWrapper<CommentEntity>()
                            .eq(CommentEntity::getId, parentId)
                            .setSql("reply_count = GREATEST(reply_count - 1, 0)"));
        }

        log.info("删除评论成功，commentId={}, videoId={}, userId={}", commentId, videoId, userId);
        return Result.ok();
    }

    /**
     * 批量加载一级评论的回复，按父 ID 分组，每组只保留前 limit 条。
     *
     * <p>一次查询取回当页所有回复，避免每条评论查一次。</p>
     */
    private Map<Long, List<CommentEntity>> loadReplies(List<Long> rootIds, int limit) {
        if (limit <= 0 || rootIds.isEmpty()) {
            return Map.of();
        }
        List<CommentEntity> replies = commentMapper.selectList(
                new LambdaQueryWrapper<CommentEntity>()
                        .in(CommentEntity::getParentId, rootIds)
                        .eq(CommentEntity::getStatus, STATUS_NORMAL)
                        .orderByAsc(CommentEntity::getCreateTime)
                        .orderByAsc(CommentEntity::getId));

        return replies.stream()
                .collect(Collectors.groupingBy(CommentEntity::getParentId))
                .entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().stream().limit(limit).toList()));
    }

    /**
     * 校验视频存在且已发布。
     */
    private VideoEntity checkVideo(Long videoId) {
        VideoEntity video = videoMapper.selectById(videoId);
        if (video == null || video.getStatus() == null || video.getStatus() != 1) {
            throw new BusinessException(ResultCode.VIDEO_NOT_FOUND);
        }
        return video;
    }

    private CommentVO toCommentVO(CommentEntity entity, List<CommentEntity> replies,
                                  Map<Long, UserEntity> userMap) {
        CommentVO vo = new CommentVO();
        vo.setId(entity.getId());
        vo.setContent(entity.getContent());
        vo.setCreateTime(entity.getCreateTime());
        vo.setLikeCount(entity.getLikeCount());
        vo.setReplyCount(entity.getReplyCount());
        vo.setAuthor(toUserBrief(userMap.get(entity.getUserId())));

        List<CommentReplyVO> replyVOs = new ArrayList<>(replies.size());
        for (CommentEntity reply : replies) {
            replyVOs.add(toReplyVO(reply, userMap));
        }
        vo.setReplies(replyVOs);
        return vo;
    }

    private CommentReplyVO toReplyVO(CommentEntity entity, Map<Long, UserEntity> userMap) {
        CommentReplyVO vo = new CommentReplyVO();
        vo.setId(entity.getId());
        vo.setContent(entity.getContent());
        vo.setCreateTime(entity.getCreateTime());
        vo.setAuthor(toUserBrief(userMap.get(entity.getUserId())));
        vo.setReplyToUser(entity.getReplyToUserId() == null
                ? null : toUserBrief(userMap.get(entity.getReplyToUserId())));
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
