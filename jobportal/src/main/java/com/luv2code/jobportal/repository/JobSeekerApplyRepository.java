package com.luv2code.jobportal.repository;

import com.luv2code.jobportal.entity.JobPostActivity;
import com.luv2code.jobportal.entity.JobSeekerApply;
import com.luv2code.jobportal.entity.JobSeekerProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface JobSeekerApplyRepository extends JpaRepository<JobSeekerApply, Integer> {

    List<JobSeekerApply> findByUserId(JobSeekerProfile userId);

    List<JobSeekerApply> findByUserIdOrderByApplyDateDesc(JobSeekerProfile userId);

    List<JobSeekerApply> findByJob(JobPostActivity job);

    boolean existsByUserIdAndJob(JobSeekerProfile userId, JobPostActivity job);

    boolean existsByUserId_UserAccountIdAndJob_PostedById_UserId(
            Integer candidateUserAccountId,
            Integer recruiterUserId
    );

    @Modifying
    @Query("DELETE FROM JobSeekerApply application WHERE application.job = :job")
    void deleteAllByJob(@Param("job") JobPostActivity job);
}
