package com.hospital.shiftscheduling.model;

import java.util.Objects;

public final class Department {

    private String id;
    private String name;

    public Department() {
    }

    public Department(String id, String name) {
        this.id = Objects.requireNonNull(id);
        this.name = Objects.requireNonNull(name);
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
