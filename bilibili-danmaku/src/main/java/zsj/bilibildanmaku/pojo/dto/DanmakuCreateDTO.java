package zsj.bilibildanmaku.pojo.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 发送弹幕接收的参数。
 *
 * <p>userId 从 token 取，不接受前端传；status 由后端置为 1。</p>
 */
@Data
public class DanmakuCreateDTO {

    /**
     * 弹幕文本
     */
    @NotBlank(message = "弹幕内容不能为空")
    @Size(max = 100, message = "弹幕内容最长 100 字")
    private String content;

    /**
     * 视频内时间点（秒）
     */
    @NotNull(message = "时间点不能为空")
    @DecimalMin(value = "0", message = "时间点不能小于 0")
    private BigDecimal time;

    /**
     * 颜色，十进制 RGB，默认白色
     */
    @Min(value = 0, message = "颜色取值必须在 0-16777215 之间")
    @Max(value = 16777215, message = "颜色取值必须在 0-16777215 之间")
    private Integer color = 16777215;

    /**
     * 1 滚动 / 2 顶部 / 3 底部
     */
    @Min(value = 1, message = "弹幕类型只能是 1、2、3")
    @Max(value = 3, message = "弹幕类型只能是 1、2、3")
    private Integer type = 1;
}
