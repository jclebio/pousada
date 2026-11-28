package br.com.pousada.gestao.repository;

import br.com.pousada.gestao.domain.entity.EmpresaConveniada;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface EmpresaConveniadaRepository extends JpaRepository<EmpresaConveniada, Long> {

    List<EmpresaConveniada> findByAtivoTrueOrderByNomeAsc();

    List<EmpresaConveniada> findAllByOrderByNomeAsc();

    Optional<EmpresaConveniada> findByNomeIgnoreCase(String nome);

    boolean existsByNomeIgnoreCase(String nome);
}
