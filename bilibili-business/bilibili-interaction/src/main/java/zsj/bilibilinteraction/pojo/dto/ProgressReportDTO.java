package zsj.bilibilinteraction.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 观看进度上报参数。
 */
@Data
public class ProgressReportDTO {

    /**
     * 观看进度（秒），服务层会按视频时长截断
     */
    @NotNull(message = "progressSeconds 不能为空")
    @Min(value = 0, message = "progressSeconds 不能小于 0")
    @Max(value = 86400, message = "progressSeconds 不能超过 86400")
    private Integer progressSeconds;
}
