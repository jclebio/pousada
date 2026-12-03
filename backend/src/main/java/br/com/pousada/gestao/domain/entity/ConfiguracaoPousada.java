package br.com.pousada.gestao.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "configuracoes_pousada")
public class ConfiguracaoPousada {

    @Id
    private Long id = 1L;

    @Column(name = "valores_hospedagem", nullable = false, columnDefinition = "TEXT")
    private String valoresHospedagem;

    @Column(name = "valor_cafe_individual", nullable = false, precision = 10, scale = 2)
    private BigDecimal valorCafeIndividual = BigDecimal.ZERO;

    @Column(name = "itens_cafe_manha", nullable = false, columnDefinition = "TEXT")
    private String itensCafeManha;

    @Column(columnDefinition = "TEXT")
    private String observacoes;

    @Column(name = "atualizado_em", nullable = false)
    private LocalDateTime atualizadoEm;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "atualizado_por")
    private Usuario atualizadoPor;

    @PrePersist
    public void prePersist() {
        if (id == null) {
            id = 1L;
        }
        if (atualizadoEm == null) {
            atualizadoEm = LocalDateTime.now();
        }
        if (valorCafeIndividual == null) {
            valorCafeIndividual = BigDecimal.ZERO;
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getValoresHospedagem() {
        return valoresHospedagem;
    }

    public void setValoresHospedagem(String valoresHospedagem) {
        this.valoresHospedagem = valoresHospedagem;
    }

    public BigDecimal getValorCafeIndividual() {
        return valorCafeIndividual;
    }

    public void setValorCafeIndividual(BigDecimal valorCafeIndividual) {
        this.valorCafeIndividual = valorCafeIndividual;
    }

    public String getItensCafeManha() {
        return itensCafeManha;
    }

    public void setItensCafeManha(String itensCafeManha) {
        this.itensCafeManha = itensCafeManha;
    }

    public String getObservacoes() {
        return observacoes;
    }

    public void setObservacoes(String observacoes) {
        this.observacoes = observacoes;
    }

    public LocalDateTime getAtualizadoEm() {
        return atualizadoEm;
    }

    public void setAtualizadoEm(LocalDateTime atualizadoEm) {
        this.atualizadoEm = atualizadoEm;
    }

    public Usuario getAtualizadoPor() {
        return atualizadoPor;
    }

    public void setAtualizadoPor(Usuario atualizadoPor) {
        this.atualizadoPor = atualizadoPor;
    }
}
