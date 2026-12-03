package com.example.catalog.entity;

import com.example.catalog.config.JpaAuditingConfig;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionListener;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

@Entity
@Table(name = "revinfo")
@RevisionEntity(CustomRevisionEntity.UserRevisionListener.class)
@Getter
@Setter
public class CustomRevisionEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @RevisionNumber
    private int rev;

    @RevisionTimestamp
    private long revtstmp;

    @Column(name = "username")
    private String username;

    public static class UserRevisionListener implements RevisionListener {
        @Override
        public void newRevision(Object revisionEntity) {
            CustomRevisionEntity revEntity = (CustomRevisionEntity) revisionEntity;
            revEntity.setUsername(JpaAuditingConfig.resolveCurrentAuditor());
        }
    }
}