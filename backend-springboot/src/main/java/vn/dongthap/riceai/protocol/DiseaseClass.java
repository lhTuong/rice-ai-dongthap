package vn.dongthap.riceai.protocol;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "disease_classes")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiseaseClass {

    @Id
    private Byte id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "name_vi", nullable = false, length = 120)
    private String nameVi;

    @Enumerated(EnumType.STRING)
    @Column(name = "pathogen_type", nullable = false, length = 20)
    private PathogenType pathogenType;

    @Column(name = "supports_segmentation", nullable = false)
    private Boolean supportsSegmentation;

    @Column(columnDefinition = "TEXT")
    private String description;
}
