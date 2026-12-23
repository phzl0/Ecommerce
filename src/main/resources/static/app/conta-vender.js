import { useEffect, useState } from "./vendor/react-bundle.js";
import { dataBr, getJson, html, postJson, requireLogin } from "./common.js";

// Marketplace, etapa 1: "Vender na LEVEL". Só empresa (CNPJ, MEI incluso); o dono da loja aprova antes do
// primeiro anúncio. CNPJ e dados de recebimento ficam cifrados no servidor.

const VAZIO = { cnpj: "", razaoSocial: "", nomeLoja: "", descricao: "", telefone: "", recebimento: "" };

const mascaraCnpj = valor => {
  const d = valor.replace(/\D/g, "").slice(0, 14);
  return d.replace(/^(\d{2})(\d)/, "$1.$2").replace(/^(\d{2})\.(\d{3})(\d)/, "$1.$2.$3")
    .replace(/\.(\d{3})(\d)/, ".$1/$2").replace(/(\d{4})(\d)/, "$1-$2");
};

function Situacao({ vendedor, onReenviar }) {
  const textos = {
    PENDENTE: "Recebemos seu cadastro. A loja analisa os dados e avisa no Correio.",
    APROVADO: "Sua loja está aprovada. O painel do vendedor, para anunciar e acompanhar vendas, chega na próxima etapa.",
    RECUSADO: "Seu cadastro foi recusado. Corrija o que o motivo indica e envie de novo.",
    SUSPENSO: "Sua loja está suspensa e os anúncios saíram da vitrine. Fale com o atendimento.",
  };
  return html`<section className="lc-account-panel lc-vender-situacao" data-status=${vendedor.status} aria-labelledby="vender-situacao">
    <h2 id="vender-situacao">${vendedor.nomeLoja} <span className="lc-vender-status">${vendedor.statusRotulo}</span></h2>
    <p>${textos[vendedor.status]}</p>
    ${vendedor.motivo ? html`<p className="lc-vender-motivo"><b>Motivo:</b> ${vendedor.motivo}</p>` : null}
    <dl className="lc-vender-dados">
      <div><dt>Razão social</dt><dd>${vendedor.razaoSocial}</dd></div>
      <div><dt>CNPJ</dt><dd>${vendedor.cnpj}</dd></div>
      <div><dt>Recebimento</dt><dd>${vendedor.recebimentoFinal}</dd></div>
      <div><dt>Pedido em</dt><dd>${dataBr(String(vendedor.criadoEm).slice(0, 10))}</dd></div>
    </dl>
    ${vendedor.status === "RECUSADO" ? html`<button type="button" className="lc-btn lc-btn-primary" onClick=${onReenviar}>Corrigir e enviar de novo</button>` : null}
  </section>`;
}

export function VenderPage({ notify }) {
  const [vendedor, setVendedor] = useState(undefined);
  const [form, setForm] = useState(VAZIO);
  const [editando, setEditando] = useState(false);
  const [erro, setErro] = useState("");
  const [enviando, setEnviando] = useState(false);

  useEffect(() => {
    getJson("/api/account/seller").then(v => setVendedor(v || null)).catch(falha => {
      if (falha.code === "AUTH_REQUIRED") requireLogin("/conta/vender");
      setVendedor(null);
    });
  }, []);

  const campo = (nome, valor) => setForm(atual => ({ ...atual, [nome]: valor }));
  const enviar = async evento => {
    evento.preventDefault();
    setErro("");
    setEnviando(true);
    try {
      const novo = await postJson("/api/account/seller", form);
      setVendedor(novo);
      setEditando(false);
      notify?.("Cadastro enviado para análise.");
    } catch (falha) {
      setErro(falha.message || "Não foi possível enviar.");
    } finally {
      setEnviando(false);
    }
  };
  const reenviar = () => {
    setForm({ ...VAZIO, razaoSocial: vendedor.razaoSocial, nomeLoja: vendedor.nomeLoja, descricao: vendedor.descricao || "", telefone: vendedor.telefone || "" });
    setEditando(true);
  };

  const mostrarForm = vendedor === null || editando;
  return html`<main className="lc-page lc-account-page lc-vender">
    <header className="lc-store-heading"><h1>Vender na LEVEL</h1>
      <p>Anuncie seus produtos para os jogadores da LEVEL. Toda compra na sua loja também rende XP, missões e VIP para o cliente.</p></header>
    ${vendedor === undefined ? html`<p className="lc-seguranca-nota" role="status">Carregando…</p>` : null}
    ${vendedor && !editando ? html`<${Situacao} vendedor=${vendedor} onReenviar=${reenviar} />` : null}
    ${mostrarForm ? html`<form className="lc-account-panel lc-vender-form" onSubmit=${enviar} aria-labelledby="vender-form">
      <h2 id="vender-form">Dados da empresa</h2>
      <p className="lc-seguranca-nota">Só empresas (CNPJ, MEI incluso). A LEVEL cobra uma comissão por venda, que varia conforme a categoria do produto. O dinheiro é liberado alguns dias depois que o cliente confirma o recebimento.</p>
      <label>CNPJ<input required inputMode="numeric" autoComplete="off" value=${form.cnpj} placeholder="00.000.000/0000-00"
        onInput=${e => campo("cnpj", mascaraCnpj(e.target.value))} /></label>
      <label>Razão social<input required minLength="3" maxLength="150" value=${form.razaoSocial} onInput=${e => campo("razaoSocial", e.target.value)} /></label>
      <label>Nome da loja<input required minLength="3" maxLength="60" value=${form.nomeLoja} onInput=${e => campo("nomeLoja", e.target.value)} />
        <small>Aparece nos anúncios e na página da sua loja.</small></label>
      <label>Sobre a loja (opcional)<textarea maxLength="500" rows="3" value=${form.descricao} onInput=${e => campo("descricao", e.target.value)}></textarea></label>
      <label>Telefone (opcional)<input type="tel" maxLength="20" value=${form.telefone} onInput=${e => campo("telefone", e.target.value)} /></label>
      <label>Onde receber<input required minLength="5" maxLength="300" autoComplete="off" value=${form.recebimento}
        placeholder="Chave Pix ou banco, agência e conta" onInput=${e => campo("recebimento", e.target.value)} />
        <small>Fica guardado cifrado. Depois de enviado, só os 4 últimos caracteres aparecem.</small></label>
      ${erro ? html`<p className="lc-form-error" role="alert">${erro}</p>` : null}
      <button type="submit" className="lc-btn lc-btn-primary" disabled=${enviando}>${enviando ? "Enviando…" : "Enviar para análise"}</button>
    </form>` : null}
  </main>`;
}
