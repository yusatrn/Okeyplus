package com.okeyplus.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "friendships", uniqueConstraints = @UniqueConstraint(columnNames = {"username", "friendUsername"}))
public class Friendship {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String username;

    @Column(nullable = false, length = 32)
    private String friendUsername;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Friendship() {
    }

    public Friendship(String username, String friendUsername) {
        this.username = username;
        this.friendUsername = friendUsername;
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getFriendUsername() { return friendUsername; }
    public Instant getCreatedAt() { return createdAt; }
}
