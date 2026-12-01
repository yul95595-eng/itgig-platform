package com.itgig.service;

import com.itgig.common.BusinessException;
import com.itgig.common.ErrorCode;
import com.itgig.domain.entity.ProjectDeliverable;
import com.itgig.domain.entity.Review;
import com.itgig.domain.entity.User;
import com.itgig.dto.ProjectDtos;
import com.itgig.dto.UserDtos;
import com.itgig.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 实体 → 视图公共组装（避免各服务重复写映射）。
 * 依赖 GrowthService/UserRepository 解析等级与用户名片。
 */
@Component
public class ViewMapper {

    private final UserRepository userRepo;
    private final GrowthService growthService;

    public ViewMapper(UserRepository userRepo, GrowthService growthService) {
        this.userRepo = userRepo;
        this.growthService = growthService;
    }

    public User user(Long id) {
        return userRepo.findById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "用户不存在: " + id));
    }

    public UserDtos.UserBrief brief(User u) {
        int level = growthService.levelOfUser(u.getId());
        return UserDtos.UserBrief.from(u, level, growthService.levelName(level));
    }

    public UserDtos.UserBrief brief(Long userId) {
        return brief(user(userId));
    }

    public static ProjectDtos.DeliverableView deliverable(ProjectDeliverable d) {
        return new ProjectDtos.DeliverableView(
                d.getId(), d.getRound(), d.getNote(), UserDtos.splitSkills(d.getFileUrls()),
                d.getStatus(), d.getStatus().getLabel(), d.getSubmittedBy(), d.getCreatedAt(),
                d.getReviewNote(), d.getReviewedAt());
    }

    public ProjectDtos.ReviewView review(Review r) {
        return new ProjectDtos.ReviewView(
                r.getId(), r.getProjectId(), r.getProject().getTitle(),
                r.getDirection(), r.getDirection().getLabel(), r.getScore(),
                r.getQualityScore(), r.getSpeedScore(), r.getServiceScore(),
                UserDtos.splitSkills(r.getTags()), r.getComment(),
                brief(r.getFromUserId()), brief(r.getToUserId()), r.getCreatedAt());
    }

    public static List<String> csv(String s) {
        return UserDtos.splitSkills(s);
    }

    public static String join(List<String> list) {
        return list == null || list.isEmpty() ? null : String.join(",", list);
    }
}
