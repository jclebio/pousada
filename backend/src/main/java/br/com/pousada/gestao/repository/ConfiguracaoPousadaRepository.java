package br.com.pousada.gestao.repository;

import br.com.pousada.gestao.domain.entity.ConfiguracaoPousada;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConfiguracaoPousadaRepository extends JpaRepository<ConfiguracaoPousada, Long> {
}
