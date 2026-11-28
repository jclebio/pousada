package br.com.pousada.gestao.dto.empresa;

public record EmpresaConveniadaResponse(
        Long id,
        String nome,
        String cnpj,
        String contato,
        Boolean ativo
) {
}
