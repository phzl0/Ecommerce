// Botão "Imprimir ou salvar em PDF" do comprovante (a CSP não permite script na própria página).
document.querySelectorAll('[data-print]').forEach(botao => botao.addEventListener('click', () => window.print()));
