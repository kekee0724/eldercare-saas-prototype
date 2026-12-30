package com.eldercare.admin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import xyz.erupt.annotation.Erupt;
import xyz.erupt.annotation.EruptField;
import xyz.erupt.annotation.sub_erupt.Power;
import xyz.erupt.annotation.sub_field.Edit;
import xyz.erupt.annotation.sub_field.View;
import xyz.erupt.annotation.sub_field.sub_edit.Search;

import java.time.LocalDateTime;

/**
 * Erupt 管理后台的演示档案维护入口，直接映射到 backend 模块 MyBatis 使用的 sys_user 表。
 * 管理端 CRUD 走 Erupt；小程序 / 机器人业务接口仍走 backend 的 Spring Boot + MyBatis REST API。
 * 所有数据均为虚构演示数据，不含真实个人信息。
 */
@Erupt(name = "演示档案（老人/家属/护理员）", power = @Power(export = true))
@Table(name = "sys_user")
@Entity
@Getter
@Setter
public class ElderCareProfileErupt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    @EruptField(views = @View(title = "ID"), edit = @Edit(title = "ID", readonly = @xyz.erupt.annotation.sub_field.Readonly))
    private Long id;

    @Column(name = "name", nullable = false, length = 64)
    @EruptField(views = @View(title = "演示名称"), edit = @Edit(title = "演示名称", notNull = true, search = @Search))
    private String name;

    @Column(name = "role", nullable = false, length = 20)
    @EruptField(views = @View(title = "角色（ELDER/FAMILY/CAREGIVER）"),
            edit = @Edit(title = "角色（ELDER/FAMILY/CAREGIVER）", notNull = true, search = @Search))
    private String role;

    @Column(name = "contact_code", length = 32)
    @EruptField(views = @View(title = "演示编号"), edit = @Edit(title = "演示编号", search = @Search))
    private String contactCode;

    @Column(name = "address", length = 255)
    @EruptField(views = @View(title = "演示地址"), edit = @Edit(title = "演示地址"))
    private String address;

    @Column(name = "remark", length = 255)
    @EruptField(views = @View(title = "备注"), edit = @Edit(title = "备注"))
    private String remark;

    @Column(name = "created_at", nullable = false)
    @EruptField(views = @View(title = "创建时间"), edit = @Edit(title = "创建时间", readonly = @xyz.erupt.annotation.sub_field.Readonly))
    private LocalDateTime createdAt;

    /** 与 MySQL 表 DEFAULT CURRENT_TIMESTAMP 保持一致，管理后台新增时无需手填时间 */
    @PrePersist
    public void fillCreatedAt() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
