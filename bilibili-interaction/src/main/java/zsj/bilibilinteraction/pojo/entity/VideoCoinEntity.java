package zsj.bilibilinteraction.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 视频投币实体，对应数据库 bilibili.video_coin 表。
 *
 * <p>一个用户对一个视频最多 2 枚，合并成一行记累计数量；投币不可撤销，所以不做删除。</p>
 */
@Data
@TableName("video_coin")
public class VideoCoinEntity {

    /**
     * 主键，雪花算法生成
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 投币人 ID
     */
    private Long userId;

    /**
     * 视频 ID
     */
    private Long videoId;

    /**
     * 该用户对该视频累计投币数，1-2
     */
    private Integer coinCount;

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
}
