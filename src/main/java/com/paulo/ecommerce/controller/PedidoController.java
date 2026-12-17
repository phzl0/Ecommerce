package com.paulo.ecommerce.controller;

import com.paulo.ecommerce.repository.PedidoExpedicaoRepository;
import com.paulo.ecommerce.service.ComprovantePedido;
import com.paulo.ecommerce.service.PedidoService;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
@RequestMapping("/pedidos")
public class PedidoController {
    private final PedidoService pedidos;
    private final PedidoExpedicaoRepository expedicoes;
    private final String razaoSocial, cnpj, endereco, email;

    public PedidoController(PedidoService pedidos, PedidoExpedicaoRepository expedicoes,
            @Value("${app.empresa.razao-social:[A PREENCHER: razão social]}") String razaoSocial,
            @Value("${app.empresa.cnpj:[A PREENCHER: CNPJ]}") String cnpj,
            @Value("${app.empresa.endereco:[A PREENCHER: endereço]}") String endereco,
            @Value("${app.empresa.email:[A PREENCHER: e-mail de atendimento]}") String email) {
        this.pedidos = pedidos;
        this.expedicoes = expedicoes;
        this.razaoSocial = razaoSocial;
        this.cnpj = cnpj;
        this.endereco = endereco;
        this.email = email;
    }

    @GetMapping
    public String meusPedidos() {
        return "forward:/index.html";
    }

    @GetMapping("/{id}")
    public String detalhe() {
        return "forward:/index.html";
    }

    /** Comprovante para imprimir ou salvar em PDF; só o dono do pedido vê, e só depois da compra aprovada. */
    @GetMapping("/{id}/comprovante")
    public String comprovante(@PathVariable Long id, Principal principal, Model model) {
        var pedido = pedidos.buscarPorIdDoUsuario(id, principal.getName());
        if (!ComprovantePedido.disponivel(pedido)) return "redirect:/pedidos/" + id;
        model.addAttribute("c", ComprovantePedido.de(pedido, expedicoes.findById(id).orElse(null), java.time.LocalDateTime.now()));
        model.addAttribute("razaoSocial", razaoSocial);
        model.addAttribute("cnpj", cnpj);
        model.addAttribute("endereco", endereco);
        model.addAttribute("email", email);
        return "pedidos/comprovante";
    }
}
