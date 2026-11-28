package br.com.pousada.gestao.dto.empresa;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record EmpresaConveniadaRequest(
        @NotBlank(message = "O nome da empresa é obrigatório.")
        @Size(max = 150, message = "O nome da empresa deve ter no máximo 150 caracteres.")
        String nome,

        @Size(max = 20, message = "O CNPJ deve ter no máximo 20 caracteres.")
        String cnpj,

        @Size(max = 150, message = "O contato deve ter no máximo 150 caracteres.")
        String contato,

        Boolean ativo
) {
}
