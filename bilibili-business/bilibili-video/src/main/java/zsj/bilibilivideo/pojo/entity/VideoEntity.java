package zsj.bilibilivideo.pojo.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 视频实体，对应数据库 bilibili.video 表。
 */
@Data
@TableName("video")
public class VideoEntity {

    /**
     * 视频 ID，由 MyBatis-Plus 雪花算法生成
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 投稿人 ID
     */
    private Long userId;

    /**
     * 分区 ID
     */
    private Integer categoryId;

    /**
     * 标题
     */
    private String title;

    /**
     * OSS 封面 URL
     */
    private String coverUrl;

    /**
     * OSS 视频 URL
     */
    private String videoUrl;

    /**
     * 简介
     */
    private String description;

    /**
     * 时长（秒）
     */
    private Integer duration;

    /**
     * 播放量
     */
    private Integer playCount;

    /**
     * 弹幕数
     */
    private Integer danmakuCount;

    /**
     * 评论数
     */
    private Integer commentCount;

    /**
     * 点赞数
     */
    private Integer likeCount;

    /**
     * 投币数
     */
    private Integer coinCount;

    /**
     * 收藏数
     */
    private Integer favoriteCount;

    /**
     * 状态：0 待审核，1 已发布，2 已下架
     */
    private Integer status;

    /**
     * 创建时间，插入时自动填充
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间，插入和更新时自动填充
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 逻辑删除：0 未删除，1 已删除
     */
    @TableLogic
    private Integer deleted;
}