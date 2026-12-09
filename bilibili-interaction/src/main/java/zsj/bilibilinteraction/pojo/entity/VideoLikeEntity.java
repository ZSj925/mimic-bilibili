package zsj.bilibilinteraction.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 视频点赞实体，对应数据库 bilibili.video_like 表。
 *
 * <p>有行即已点赞，取消时物理删除该行；唯一索引 uk_user_video 保证幂等。</p>
 */
@Data
@TableName("video_like")
public class VideoLikeEntity {

    /**
     * 主键，雪花算法生成
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 点赞人 ID
     */
    private Long userId;

    /**
     * 视频 ID
     */
    private Long videoId;

    /**
     * 创建时间，插入时自动填充
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
