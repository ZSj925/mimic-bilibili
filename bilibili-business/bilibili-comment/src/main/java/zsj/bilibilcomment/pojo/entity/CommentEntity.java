package zsj.bilibilcomment.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论实体，对应数据库 bilibili.comment 表。
 *
 * <p>两级结构：{@code parentId = 0} 为一级评论，否则为回复。
 * {@code replyCount} 只对一级评论有意义，回复恒为 0。</p>
 */
@Data
@TableName("comment")
public class CommentEntity {

    /**
     * 评论 ID，雪花算法生成
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 视频 ID
     */
    private Long videoId;

    /**
     * 评论人 ID
     */
    private Long userId;

    /**
     * 父评论 ID，0 为一级评论
     */
    private Long parentId;

    /**
     * 被回复用户 ID，仅回复有值
     */
    private Long replyToUserId;

    /**
     * 评论内容
     */
    private String content;

    /**
     * 评论点赞数，当前恒为 0
     */
    private Integer likeCount;

    /**
     * 该评论的回复数，仅一级评论有意义
     */
    private Integer replyCount;

    /**
     * 状态：0 隐藏，1 正常
     */
    private Integer status;

    /**
     * 创建时间，插入时自动填充
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 逻辑删除：0 未删除，1 已删除
     */
    @TableLogic
    private Integer deleted;
}
