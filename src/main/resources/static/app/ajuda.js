import { useState } from "./vendor/react-bundle.js";
import { Icon } from "./experience.js";
import { AppLink, html } from "./common.js";

// Textos que repetem regras da loja: ao mudar uma regra (prazos, pagamento, passe), atualize aqui.
const topics = [
  ["truck", "Entrega", [
    ["Quanto custa e quando chega?", "Informe o CEP na página do produto ou na finalização da compra. O frete depende da região e do peso, e a previsão é em dias úteis contados da aprovação do pagamento. Fins de semana e feriados nacionais não contam."],
    ["Como acompanho meu pedido?", "Abra Meus pedidos e escolha a compra. Lá ficam as etapas, a transportadora e o código de rastreio assim que o pedido é enviado."],
    ["Meu pedido não chegou. E agora?", "Passada a previsão de entrega, o botão para avisar que não recebeu aparece dentro do pedido. A loja responde no prazo mostrado ali e, sem resposta, o reembolso é aprovado automaticamente."],
    ["Posso mudar o endereço depois de comprar?", "Fale com a loja pelo atendimento do pedido o quanto antes. Depois do envio não dá mais para mudar."],
  ]],
  ["refresh", "Troca, devolução e cancelamento", [
    ["Desisti da compra. Posso devolver?", "Sim, em até 7 dias depois de receber. Abra o pedido, peça a devolução e, se puder, envie fotos. Quando for autorizada, você recebe o código de postagem e a loja paga o frete de volta."],
    ["O produto chegou com defeito.", "Você tem 90 dias depois de receber para pedir a troca, pelo próprio pedido. Fotos do defeito agilizam a análise."],
    ["Como cancelo um pedido?", "Antes do envio, use a opção de cancelar dentro do pedido. Se a separação ainda não começou, o reembolso é aprovado na hora; se já começou, a loja confirma antes."],
    ["Códigos digitais podem ser devolvidos?", "Depois de liberado, o código não volta à venda. Se ele não funcionar, fale com a loja pelo atendimento do pedido."],
  ]],
  ["card", "Pix, cartão e descontos", [
    ["Quais formas de pagamento vocês aceitam?", "Pix e cartão de crédito, pelo Mercado Pago. A loja não vê nem guarda os dados do seu cartão."],
    ["Como funciona o desconto no Pix?", "Alguns produtos têm um preço menor para quem paga com Pix. Quando você escolhe esse preço, o pagamento do pedido é feito só por Pix."],
    ["Dá para parcelar?", "Sim, em até 12x no cartão, com juros. O valor de cada parcela aparece no Mercado Pago antes de confirmar."],
    ["Paguei e o pedido ainda está pendente.", "O Pix costuma ser confirmado em poucos minutos; o cartão pode passar por análise. Você recebe um aviso assim que o pagamento for aprovado."],
  ]],
  ["gift", "Passe LEVEL, XP e recompensas", [
    ["O que é o Passe LEVEL?", "É um programa gratuito que muda a cada mês. Você ganha XP comprando e cumprindo missões, sobe de nível e resgata recompensas. Todas têm regra clara: nada é sorteado."],
    ["Quando recebo o XP de uma compra?", "Depois que o pagamento é aprovado, na temporada do mês da aprovação."],
    ["O que acontece com meu XP se eu devolver?", "O XP, as missões, os eventos e os pontos VIP da compra são recalculados na mesma proporção do valor reembolsado. Você vê o impacto antes de confirmar o pedido de devolução."],
    ["Como uso um cupom que ganhei?", "Ele fica no seu Baú. É pessoal, vale uma vez e é aplicado no carrinho ou na finalização da compra."],
  ]],
  ["user", "Conta e privacidade", [
    ["Por que pedem meu CPF?", "A conta precisa ser de um adulto responsável pelas compras. O CPF confirma o titular e evita contas repetidas."],
    ["Esqueci minha senha.", "Na tela de entrar, use a opção de recuperar a senha. Você recebe um link no e-mail do cadastro."],
    ["Posso guardar mais de um endereço?", "Sim. Em Endereços de entrega você salva até 10 e escolhe um na hora de pagar."],
    ["Como baixo meus dados ou excluo a conta?", "Em Minha conta, abra Privacidade e dados."],
  ]],
];

const plain = text => text.normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase();

export function HelpPage({ auth }) {
  const [query, setQuery] = useState("");
  const words = plain(query).split(/\s+/).filter(Boolean);
  const visible = topics.map(([icon, title, questions]) => [icon, title,
    questions.filter(([question, answer]) => words.every(word => plain(`${title} ${question} ${answer}`).includes(word)))])
    .filter(([, , questions]) => questions.length);
  return html`<main className="lc-page lc-help-page">
    <header className="lc-store-heading"><h1>Central de ajuda</h1>
      <label className="lc-help-search">O que você procura?<input type="search" maxLength="60" value=${query}
        placeholder="Ex.: devolução, Pix, XP" onChange=${event => setQuery(event.target.value)} /></label></header>
    ${visible.map(([icon, title, questions]) => html`<section key=${title} aria-label=${title}>
      <h2><${Icon} name=${icon} /> ${title}</h2>
      ${questions.map(([question, answer]) => html`<details key=${`${question}${words.length > 0}`} open=${words.length > 0}>
        <summary>${question}</summary><p>${answer}</p></details>`)}
    </section>`)}
    ${!visible.length ? html`<p role="status" className="lc-empty-state">Nenhuma resposta para "${query}". Fale com a gente pelos canais abaixo.</p>` : null}
    <section className="lc-help-contact" aria-label="Falar com a loja"><h2>Não achou o que precisava?</h2>
      <p>Para falar sobre uma compra, abra o pedido e use o atendimento: a loja já vê tudo sobre ele.</p>
      <div className="lc-inline-actions"><${AppLink} href="/pedidos" className="lc-btn lc-btn-primary">Ver meus pedidos<//>
        ${auth.emailAtendimento ? html`<a className="lc-btn lc-btn-ghost" href=${`mailto:${auth.emailAtendimento}`}>Escrever para a loja</a>` : null}</div>
    </section>
  </main>`;
}
