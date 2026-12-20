package zsj.bilibildanmaku.pojo.vo;

import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 弹幕列表项。
 */
@Data
public class DanmakuVO {

    /**
     * 弹幕 ID，雪花 ID 超出 JS 安全整数范围，序列化为字符串
     */
    @JsonSerialize(using = ToStringSerializer.class)
    private Long id;

    /**
     * 视频内时间点（秒，2 位小数）
     */
    private BigDecimal time;

    /**
     * 弹幕文本
     */
    private String content;

    /**
     * 颜色，十进制 RGB
     */
    private Integer color;

    /**
     * 1 滚动 / 2 顶部 / 3 底部
     */
    private Integer type;
}
