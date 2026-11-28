package br.com.pousada.gestao.dto.hospedagem;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record QuitarEmpresaLoteRequest(
        @NotEmpty(message = "Informe ao menos uma hospedagem para quitação.")
        List<Long> hospedagemIds
) {
}
