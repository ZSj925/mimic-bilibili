package zsj.bilibilicommon.result;

import lombok.Data;

import java.util.List;

/**
 * 通用分页响应。
 *
 * @param <T> 当前页的数据类型
 */
@Data
public class PageVO<T> {

    /** 当前页数据 */
    private List<T> records;

    /** 总条数 */
    private long total;

    /** 当前页码，从 1 开始 */
    private long page;

    /** 每页条数 */
    private long size;

    /** 总页数 */
    private long pages;

    public static <T> PageVO<T> of(List<T> records, long total, long page, long size) {
        PageVO<T> vo = new PageVO<>();
        vo.setRecords(records);
        vo.setTotal(total);
        vo.setPage(page);
        vo.setSize(size);
        vo.setPages(size > 0 ? (total + size - 1) / size : 0);
        return vo;
    }
}
