package zsj.bilibilinteraction.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import zsj.bilibilicommon.result.PageVO;
import zsj.bilibilicommon.result.Result;
import zsj.bilibilinteraction.pojo.dto.CoinDTO;
import zsj.bilibilinteraction.pojo.dto.FavoriteListDTO;
import zsj.bilibilinteraction.pojo.vo.CoinVO;
import zsj.bilibilinteraction.pojo.vo.FavoriteVO;
import zsj.bilibilinteraction.pojo.vo.InteractionVO;
import zsj.bilibilinteraction.pojo.vo.LikeVO;
import zsj.bilibilinteraction.service.InteractionService;
import zsj.bilibilivideo.pojo.vo.VideoCardVO;

/**
 * 互动相关接口：点赞、投币、收藏、状态查询。
 */
@RestController
public class InteractionController {

    private final InteractionService interactionService;

    public InteractionController(InteractionService interactionService) {
        this.interactionService = interactionService;
    }

    /**
     * 点赞
     *
     * @param id 视频 ID
     * @return 点赞状态与最新点赞数
     */
    @PostMapping("/videos/{id}/like")
    public Result<LikeVO> like(@PathVariable("id") Long id) {
        return interactionService.like(id);
    }

    /**
     * 取消点赞
     *
     * @param id 视频 ID
     * @return 点赞状态与最新点赞数
     */
    @DeleteMapping("/videos/{id}/like")
    public Result<LikeVO> unlike(@PathVariable("id") Long id) {
        return interactionService.unlike(id);
    }

    /**
     * 投币
     *
     * @param id  视频 ID
     * @param dto 投币数量
     * @return 投币状态、视频投币数、我的投币数、剩余余额
     */
    @PostMapping("/videos/{id}/coin")
    public Result<CoinVO> coin(@PathVariable("id") Long id,
                               @RequestBody(required = false) @Valid CoinDTO dto) {
        return interactionService.coin(id, dto == null ? new CoinDTO() : dto);
    }

    /**
     * 收藏
     *
     * @param id 视频 ID
     * @return 收藏状态与最新收藏数
     */
    @PostMapping("/videos/{id}/favorite")
    public Result<FavoriteVO> favorite(@PathVariable("id") Long id) {
        return interactionService.favorite(id);
    }

    /**
     * 取消收藏
     *
     * @param id 视频 ID
     * @return 收藏状态与最新收藏数
     */
    @DeleteMapping("/videos/{id}/favorite")
    public Result<FavoriteVO> unfavorite(@PathVariable("id") Long id) {
        return interactionService.unfavorite(id);
    }

    /**
     * 查询当前用户的收藏列表
     *
     * @param query 分页参数
     * @return 收藏视频分页
     */
    @GetMapping("/users/me/favorites")
    public Result<PageVO<VideoCardVO>> favorites(@Valid FavoriteListDTO query) {
        return interactionService.listFavorites(query);
    }

    /**
     * 查询当前用户对该视频的互动状态
     *
     * @param id 视频 ID
     * @return 互动状态与计数
     */
    @GetMapping("/videos/{id}/interaction")
    public Result<InteractionVO> interaction(@PathVariable("id") Long id) {
        return interactionService.interaction(id);
    }
}
