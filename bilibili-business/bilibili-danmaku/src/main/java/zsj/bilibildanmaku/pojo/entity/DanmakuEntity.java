package zsj.bilibildanmaku.pojo.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 弹幕实体，对应数据库 bilibili.danmaku 表。
 *
 * <p>弹幕挂在视频下，{@code time} 是视频内时间点而非真实时间。
 * 无 updateTime：弹幕不支持编辑。</p>
 */
@Data
@TableName("danmaku")
public class DanmakuEntity {

    /**
     * 弹幕 ID，雪花算法生成
     */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 视频 ID
     */
    private Long videoId;

    /**
     * 发送人 ID
     */
    private Long userId;

    /**
     * 弹幕文本
     */
    private String content;

    /**
     * 视频内时间点（秒），用 BigDecimal 避免浮点误差
     */
    private BigDecimal time;

    /**
     * 颜色，十进制 RGB，默认白色 16777215
     */
    private Integer color;

    /**
     * 1 滚动 / 2 顶部 / 3 底部
     */
    private Integer type;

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
