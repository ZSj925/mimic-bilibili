package zsj.bilibildanmaku.pojo.dto;

import jakarta.validation.constraints.DecimalMin;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 拉取弹幕的查询参数。
 *
 * <p>start / end 都不传时返回全量。</p>
 */
@Data
public class DanmakuQueryDTO {

    /**
     * 起始时间点（秒，含）
     */
    @DecimalMin(value = "0", message = "start 不能小于 0")
    private BigDecimal start;

    /**
     * 结束时间点（秒，含）
     */
    @DecimalMin(value = "0", message = "end 不能小于 0")
    private BigDecimal end;
}
