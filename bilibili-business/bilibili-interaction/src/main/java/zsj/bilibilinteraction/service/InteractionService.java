package zsj.bilibilinteraction.service;

import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilinteraction.pojo.dto.CoinDTO;
import zsj.bilibilinteraction.pojo.dto.FavoriteListDTO;
import zsj.bilibilinteraction.pojo.vo.CoinVO;
import zsj.bilibilinteraction.pojo.vo.FavoriteVO;
import zsj.bilibilinteraction.pojo.vo.InteractionVO;
import zsj.bilibilinteraction.pojo.vo.LikeVO;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;

/**
 * 互动服务：点赞、投币、收藏。
 */
public interface InteractionService {

    /**
     * 点赞（幂等）。
     *
     * @param videoId 视频 ID
     * @return 点赞状态与最新点赞数
     */
    Result<LikeVO> like(Long videoId);

    /**
     * 取消点赞（幂等）。
     *
     * @param videoId 视频 ID
     * @return 点赞状态与最新点赞数
     */
    Result<LikeVO> unlike(Long videoId);

    /**
     * 投币。
     *
     * @param videoId 视频 ID
     * @param dto     投币数量
     * @return 投币状态、视频投币数、我的投币数、剩余余额
     */
    Result<CoinVO> coin(Long videoId, CoinDTO dto);

    /**
     * 收藏（幂等）。
     *
     * @param videoId 视频 ID
     * @return 收藏状态与最新收藏数
     */
    Result<FavoriteVO> favorite(Long videoId);

    /**
     * 取消收藏（幂等）。
     *
     * @param videoId 视频 ID
     * @return 收藏状态与最新收藏数
     */
    Result<FavoriteVO> unfavorite(Long videoId);

    /**
     * 查询当前用户的收藏列表，按收藏时间倒序分页。
     *
     * @param query 分页参数
     * @return 当前页视频卡片
     */
    Result<PageVO<VideoCardVO>> listFavorites(FavoriteListDTO query);

    /**
     * 查询当前用户对该视频的互动状态。
     *
     * @param videoId 视频 ID
     * @return 互动状态与计数
     */
    Result<InteractionVO> interaction(Long videoId);
}
