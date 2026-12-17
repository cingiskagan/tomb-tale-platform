package com.tombtale.serviceplayer.entity;

import com.tombtale.commons.entity.BaseEntity;
import com.tombtale.serviceplayer.domain.ProgressKind;
import com.tombtale.serviceplayer.dto.ProgressEntry;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * One game session of a character: the game server's last report number in it and the XP gained since the join.
 */
@Getter
@SuperBuilder
@NoArgsConstructor
@Entity
@Table(name = "progress_sessions")
public class ProgressSession extends BaseEntity {

    private static final Comparator<Gain> BY_KIND_AND_CODE = Comparator.comparing(Gain::kind).thenComparing(Gain::code);

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "character_id", nullable = false)
    private GameCharacter character;

    /** The id the game server made when the player joined. */
    @Column(nullable = false)
    private UUID sessionId;

    @Column(nullable = false)
    private long lastReportNumber;

    /** Every kind and code the session reported, with its last gain. */
    @Getter(AccessLevel.NONE)
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    @Builder.Default
    private List<Gain> gains = new ArrayList<>();

    /** The XP this session last reported for one kind and code, or 0 when it reported none. */
    public long lastGain(ProgressKind kind, String code) {
        return gains.stream()
                .filter(gain -> gain.kind() == kind && gain.code().equals(code))
                .mapToLong(Gain::experiencePoints)
                .findFirst()
                .orElse(0L);
    }

    /** The first kind and code this session reported that the rows leave out, as "KIND CODE". */
    public Optional<String> leftOut(List<ProgressEntry> rows) {
        return gains.stream()
                .filter(gain -> rows.stream().noneMatch(row -> row.kind() == gain.kind() && row.code().equals(gain.code())))
                .map(gain -> gain.kind() + " " + gain.code())
                .findFirst();
    }

    /** Takes the report's number and gains, which list every row the session reported. */
    public void record(long reportNumber, List<ProgressEntry> reported) {
        gains = reported.stream()
                .map(row -> new Gain(row.kind(), row.code(), row.experiencePoints()))
                .sorted(BY_KIND_AND_CODE)
                .toList();
        lastReportNumber = reportNumber;
    }

    /**
     * One kind and code's XP gained in the session, as the {@code gains} column keeps it.
     *
     * @param experiencePoints the XP gained since the join
     */
    public record Gain(ProgressKind kind, String code, long experiencePoints) {
    }
}
