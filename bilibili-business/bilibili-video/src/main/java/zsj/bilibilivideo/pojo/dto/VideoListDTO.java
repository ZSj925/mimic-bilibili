package zsj.bilibilivideo.pojo.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;


@Data
public class VideoListDTO {

    /**
     * 页码
     */
    @Min(value = 1, message = "page 必须大于等于 1")
    private long page = 1;

    /**
     * 每页的页数
     */
    @Min(value = 1, message = "size 最小为 1")
    @Max(value = 50, message = "size 最大为 50")
    private long size = 10;

    /**
     * 按分区过滤
     */
    private Integer categoryId;

    /**
     * 按作者过滤
     */
    private Long userId;

    /**
     * 搜索关键词，匹配标题或简介
     */
    @Size(max = 50, message = "keyword 最长 50 个字符")
    private String keyword;

    /**
     * 排序：`new` 最新 / `hot` 最热
     */
    @Pattern(regexp = "new|hot", message = "sort 只支持 new 或 hot")
    private String sort = "new";
}
