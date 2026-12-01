package com.itgig.repository;

import com.itgig.domain.entity.Review;
import com.itgig.domain.enums.ReviewDirection;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long>, JpaSpecificationExecutor<Review> {

    /** 一项目每方向仅一条（§4.7），重复评价抛 5005 */
    boolean existsByProjectIdAndDirection(Long projectId, ReviewDirection direction);

    Optional<Review> findByProjectIdAndDirection(Long projectId, ReviewDirection direction);

    List<Review> findByProjectId(Long projectId);

    /**
     * 评价写入后重算对方均分（§6.6，简单平均）。
     * 必须按 direction 过滤：一个用户可以同时是客户与开发者（双身份），
     * 若不区分方向，开发者方向的 5 星会污染其客户身份均分（反之亦然）。
     */
    @Query("select coalesce(avg(r.score), 0) from Review r where r.toUserId = :uid and r.direction = :direction")
    Double avgScoreByToUserAndDirection(@Param("uid") Long userId,
                                        @Param("direction") ReviewDirection direction);

    /** 与均分同口径的方向计数（写入 dev_rating_count / client_rating_count） */
    long countByToUserIdAndDirection(Long toUserId, ReviewDirection direction);

    long countByToUserIdAndScore(Long toUserId, Integer score);
}
