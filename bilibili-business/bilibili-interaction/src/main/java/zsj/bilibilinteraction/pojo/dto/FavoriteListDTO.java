package zsj.bilibilinteraction.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

/**
 * 当前用户收藏列表的分页查询参数。
 */
@Data
public class FavoriteListDTO {

    /**
     * 页码，从 1 开始
     */
    @Min(value = 1, message = "page 必须大于等于 1")
    private long page = 1;

    /**
     * 每页条数
     */
    @Min(value = 1, message = "size 最小为 1")
    @Max(value = 50, message = "size 最大为 50")
    private long size = 10;
}
