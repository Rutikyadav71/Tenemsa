package com.tenemsa.platform.timetrack.service;

import com.tenemsa.platform.notification.service.NotificationService;
import com.tenemsa.platform.project.issue.model.Issue;
import com.tenemsa.platform.project.issue.model.IssueStatus;
import com.tenemsa.platform.project.issue.repository.IssueRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.*;

/**
 * Each morning, one in-app reminder per person: tasks due today or tomorrow and, on Mondays, a count of late ones.
 * One message per person keeps it from becoming noise. Runs on the app server (single instance); a second instance would repeat it.
 */
@Component
public class DueReminderJob {

    private static final Logger log = LoggerFactory.getLogger(DueReminderJob.class);
    private final IssueRepository issues;
    private final NotificationService notifications;
    private volatile LocalDate lastRun;

    public DueReminderJob(IssueRepository issues, NotificationService notifications) { this.issues = issues; this.notifications = notifications; }

    @Scheduled(cron = "${app.reminders.cron:0 30 8 * * *}")
    public void run() {
        LocalDate today = LocalDate.now();
        if (today.equals(lastRun)) return;
        lastRun = today;
        try { send(today); } catch (Exception e) { log.warn("The due-date reminder run failed: {}", e.toString()); }
    }

    /** Public so tests can call it directly. Returns how many reminders were sent. */
    public int send(LocalDate today) {
        boolean monday = today.getDayOfWeek() == DayOfWeek.MONDAY;
        Map<String, int[]> perPerson = new HashMap<>(); // key companyId:empId -> [soon, late]
        for (Issue i : issues.findOpenDueUntil(today.plusDays(1), IssueStatus.DONE)) {
            int[] a = perPerson.computeIfAbsent(i.getCompanyId() + ":" + i.getAssigneeEmpId(), k -> new int[2]);
            if (i.getDueDate().isBefore(today)) a[1]++; else a[0]++;
        }
        int sent = 0;
        for (Map.Entry<String, int[]> en : perPerson.entrySet()) {
            int soon = en.getValue()[0], late = monday ? en.getValue()[1] : 0;
            if (soon == 0 && late == 0) continue;
            String[] k = en.getKey().split(":");
            StringBuilder msg = new StringBuilder();
            if (soon > 0) msg.append(soon).append(soon == 1 ? " task is" : " tasks are").append(" due today or tomorrow");
            if (late > 0) msg.append(msg.length() > 0 ? ", and " : "").append(late).append(late == 1 ? " task is" : " tasks are").append(" overdue");
            notifications.sendInAppOnly(Long.valueOf(k[0]), List.of(Integer.valueOf(k[1])), "TASK_DUE", msg + ".");
            sent++;
        }
        return sent;
    }
}
