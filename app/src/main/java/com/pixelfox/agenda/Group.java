package com.pixelfox.agenda;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@com.google.firebase.firestore.IgnoreExtraProperties
public class Group implements Serializable {
    private String id;
    private String name;
    private List<String> adminIds = new ArrayList<>();
    private String adminId; // Para compatibilidad con documentos antiguos
    private String inviteCode;
    private List<String> memberIds = new ArrayList<>();

    public Group() {}

    public Group(String name, String adminId) {
        this.id = UUID.randomUUID().toString();
        this.name = name;
        this.adminId = adminId;
        this.adminIds = new ArrayList<>();
        this.adminIds.add(adminId);
        this.inviteCode = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        this.memberIds = new ArrayList<>();
        this.memberIds.add(adminId);
    }

    // Getters and Setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getInviteCode() { return inviteCode; }
    public void setInviteCode(String inviteCode) { this.inviteCode = inviteCode; }
    
    public List<String> getAdminIds() { 
        if (adminIds == null) adminIds = new ArrayList<>();
        if (adminIds.isEmpty() && adminId != null) adminIds.add(adminId);
        return adminIds; 
    }
    public void setAdminIds(List<String> adminIds) { this.adminIds = adminIds; }
    
    public String getAdminId() { return adminId; }
    public void setAdminId(String adminId) { this.adminId = adminId; }

    public List<String> getMemberIds() { 
        if (memberIds == null) memberIds = new ArrayList<>();
        return memberIds; 
    }
    public void setMemberIds(List<String> memberIds) { this.memberIds = memberIds; }

    public boolean isAdmin(String userId) {
        if (userId == null) return false;
        return (adminIds != null && adminIds.contains(userId)) || userId.equals(adminId);
    }
}
