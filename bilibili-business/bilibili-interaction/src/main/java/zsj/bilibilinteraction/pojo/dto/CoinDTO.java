package zsj.bilibilinteraction.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 投币接收的参数。
 *
 * <p>userId 从 token 取，不接受前端传。</p>
 */
@Data
public class CoinDTO {

    /**
     * 本次投币数量，1-2，默认 1
     */
    @Min(value = 1, message = "count 必须是 1 或 2")
    @Max(value = 2, message = "count 必须是 1 或 2")
    private Integer count = 1;
}
