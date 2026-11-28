package org.verduttio.dominicanappbackend.domain;

import jakarta.persistence.*;

import java.time.LocalDate;

@Entity
@Table(name = "salka_duties")
public class SalkaDuty {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate date;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Integer pora;

    public SalkaDuty() {
    }

    public Long getId() {
        return id;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public Integer getPora() {
        return pora;
    }

    public void setPora(Integer pora) {
        this.pora = pora;
    }
}