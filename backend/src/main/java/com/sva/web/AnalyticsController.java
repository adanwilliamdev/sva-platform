package com.sva.web;

import com.sva.domain.User;
import com.sva.domain.UserType;
import com.sva.dto.AnalyticsDtos.RecruiterAnalytics;
import com.sva.security.CurrentUser;
import com.sva.security.Roles;
import com.sva.service.AnalyticsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/analytics")
public class AnalyticsController {

    private final AnalyticsService analytics;

    public AnalyticsController(AnalyticsService analytics) {
        this.analytics = analytics;
    }

    /** Dashboard consolidado do recrutador em uma única chamada. */
    @GetMapping("/recruiter")
    public RecruiterAnalytics recruiter(@CurrentUser User user) {
        Roles.require(user, UserType.RECRUITER, "Only recruiters can access analytics");
        return analytics.recruiter(user);
    }
}
