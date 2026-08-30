package com.taskmaster.team.domain;

public enum TeamRole {
    OWNER(3),
    ADMIN(2),
    MEMBER(1);

    private final int rank;

    TeamRole(int rank) {
        this.rank = rank;
    }

    public boolean atLeast(TeamRole other) {
        return this.rank >= other.rank;
    }
}
