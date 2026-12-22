// Comportamento das páginas Thymeleaf antigas, sem JavaScript inline (a CSP não permite).
(() => {
  const quantidade = () => document.getElementById('quantidade');

  document.addEventListener('click', (event) => {
    const alvo = event.target.closest('[data-qtd-delta], [data-adicionar-qtd], [data-buscar-cep], [data-voltar]');
    if (!alvo) return;
    if (alvo.hasAttribute('data-qtd-delta')) {
      const input = quantidade();
      input.value = Math.max(1, (parseInt(input.value, 10) || 1) + parseInt(alvo.dataset.qtdDelta, 10));
    } else if (alvo.hasAttribute('data-adicionar-qtd')) {
      adicionarAoCarrinho(alvo.dataset.id, parseInt(quantidade().value, 10) || 1);
    } else if (alvo.hasAttribute('data-buscar-cep')) {
      buscarCep();
    } else if (alvo.hasAttribute('data-voltar')) {
      history.back();
    }
  });

  document.addEventListener('input', (event) => {
    if (!event.target.matches('[data-mascara-cep]')) return;
    let v = event.target.value.replace(/\D/g, '');
    if (v.length > 5) v = v.slice(0, 5) + '-' + v.slice(5, 8);
    event.target.value = v;
  });

  function aviso(texto, cor) {
    const feedback = document.getElementById('cep-feedback');
    feedback.textContent = texto;
    feedback.style.color = cor;
  }

  function buscarCep() {
    const cep = document.getElementById('cep').value.replace(/\D/g, '');
    if (cep.length !== 8) return aviso('CEP inválido.', '#e74c3c');
    aviso('Buscando...', '#999');
    fetch(`/api/cep/${cep}`)
      .then((r) => r.json())
      .then((data) => {
        if (data.erro) return aviso('CEP não encontrado.', '#e74c3c');
        document.getElementById('logradouro').value = data.logradouro || '';
        document.getElementById('bairro').value = data.bairro || '';
        document.getElementById('cidade').value = data.localidade || '';
        document.getElementById('uf').value = data.uf || '';
        if (data.complemento) document.getElementById('complemento').value = data.complemento;
        aviso('Endereço encontrado.', '#27ae60');
      })
      .catch(() => aviso('Erro ao buscar CEP.', '#e74c3c'));
  }
})();
