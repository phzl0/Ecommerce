/** Perfil de jogador (etapa 8): página pública e edição em "Meu perfil". Carregado só quando aberto. */
import { useEffect, useState } from "./vendor/react-bundle.js";
import { AppLink, getJson, html, putJson, requireLogin } from "./common.js";
import { Moldura } from "./molduras.js";
import { SeloGema } from "./vip-arte.js";

const MOLDURAS = [
  ["bronze", "Aro de Bronze", "comum", 1], ["prata", "Guarda de Prata", "raro", 10],
  ["runas", "Selo das Runas", "epico", 20], ["coroa", "Coroa do Campeão", "lendario", 30],
];
const RARIDADE = { comum: "Comum", raro: "Rara", epico: "Épica", lendario: "Lendária" };
const corSelo = mult => (mult >= 4 ? "lendario" : mult === 3 ? "epico" : mult === 2 ? "raro" : "comum");

/** /jogador/{código}: o que é do jogo, nunca dados da conta. */
export function PublicProfilePage({ route }) {
  const codigo = decodeURIComponent(new URL(route, location.origin).pathname.split("/")[2] || "");
  const [jogador, setJogador] = useState(null);
  const [erro, setErro] = useState("");

  useEffect(() => {
    let ativo = true;
    setJogador(null); setErro("");
    getJson(`/api/store/jogadores/${encodeURIComponent(codigo)}`)
      .then(dados => { if (ativo) setJogador(dados); })
      .catch(() => { if (ativo) setErro("Este perfil não existe ou está escondido pelo jogador."); });
    return () => { ativo = false; };
  }, [codigo]);

  if (erro) return html`<main className="lc-page lc-jogador"><section className="lc-jogo-painel lc-jogador-vazio">
    <h1>Perfil não encontrado</h1><p>${erro}</p><${AppLink} href="/passe" className="lc-btn lc-btn-primary">Conhecer o Passe LEVEL<//></section></main>`;
  if (!jogador) return html`<main className="lc-page lc-jogador"><p role="status">Carregando perfil…</p></main>`;

  const molduraAtual = MOLDURAS.find(m => m[0] === jogador.moldura) || MOLDURAS[0];
  return html`<main className="lc-page lc-jogador">
    <section className="lc-jogo-painel lc-jogador-topo" data-raridade=${molduraAtual[2]} aria-labelledby="jogador-nome">
      <${Moldura} chave=${jogador.moldura} letra=${jogador.inicial} tamanho=${168} nivel=${jogador.nivelMaximo} />
      <div>
        <small className="lc-bau-rotulo">Perfil de jogador</small>
        <h1 id="jogador-nome">${jogador.nome}</h1>
        <p className="lc-jogador-moldura"><span className="lc-tag-raridade" data-raridade=${molduraAtual[2]}>${RARIDADE[molduraAtual[2]]}</span> ${molduraAtual[1]}</p>
        <dl className="lc-jogador-numeros">
          <div><dt>Nível mais alto</dt><dd>${jogador.nivelMaximo}</dd></div>
          ${jogador.temporada ? html`<div><dt>${jogador.temporada}</dt><dd>Nível ${jogador.nivelTemporada}</dd></div>` : null}
          <div><dt>VIP</dt><dd className="lc-jogador-vip">${jogador.vipSelo ? html`<${SeloGema} tipo=${jogador.vipSelo} tamanho=${26} />` : null}${jogador.vip}</dd></div>
          <div><dt>Selos</dt><dd>${jogador.selos.length}</dd></div>
          <div><dt>Avaliações</dt><dd>${jogador.avaliacoes}</dd></div>
        </dl>
        ${jogador.membroDesde ? html`<p className="lc-jogador-desde">Jogando desde ${jogador.membroDesde}</p>` : null}
      </div>
    </section>

    <section className="lc-jogo-painel" aria-labelledby="jogador-molduras">
      <h2 id="jogador-molduras">Molduras <small>${jogador.molduras.length} de ${MOLDURAS.length}</small></h2>
      <ul className="lc-jogador-grade">${MOLDURAS.map(([chave, nome, raridade, nivel]) => {
        const tem = jogador.molduras.includes(chave);
        return html`<li key=${chave} data-conquistada=${tem ? "true" : "false"} data-raridade=${raridade}>
          <${Moldura} chave=${chave} letra=${jogador.inicial} tamanho=${64} />
          <strong>${nome}</strong><small>${tem ? RARIDADE[raridade] : `Nível ${nivel} do passe`}</small></li>`;
      })}</ul>
    </section>

    <section className="lc-jogo-painel" aria-labelledby="jogador-selos">
      <h2 id="jogador-selos">Selos de eventos</h2>
      ${jogador.selos.length ? html`<ul className="lc-jogador-selos">${jogador.selos.map(selo => html`
        <li key=${selo.evento + selo.quando} data-raridade=${corSelo(selo.multiplicador)}>
          <span aria-hidden="true">${selo.multiplicador}×</span><strong>${selo.nome}</strong><small>${selo.evento} · ${selo.quando}</small></li>`)}</ul>`
        : html`<p className="lc-jogador-vazio-texto">Nenhum selo ainda. Selos vêm dos eventos do passe.</p>`}
    </section>
  </main>`;
}

/** Aba "Perfil de jogador" em Meu perfil: nome de exibição, perfil público ou escondido e moldura. */
export function PerfilJogador({ notify }) {
  const [meu, setMeu] = useState(null);
  const [form, setForm] = useState(null);
  const [erro, setErro] = useState("");
  const [salvando, setSalvando] = useState(false);

  function carregar(dados) {
    setMeu(dados);
    setForm({ nomeExibicao: dados.nomeExibicao || "", publico: dados.publico, moldura: dados.moldura || "" });
  }

  useEffect(() => {
    getJson("/api/account/perfil-publico").then(carregar)
      .catch(falha => { if (falha.code === "AUTH_REQUIRED") requireLogin(); else setErro("Não foi possível carregar seu perfil de jogador."); });
  }, []);

  async function salvar(evento) {
    evento.preventDefault();
    setSalvando(true); setErro("");
    try {
      carregar(await putJson("/api/account/perfil-publico", form));
      notify("Perfil de jogador salvo");
    } catch (falha) {
      if (falha.code === "AUTH_REQUIRED") requireLogin();
      else setErro(falha.message || "Não foi possível salvar.");
    } finally {
      setSalvando(false);
    }
  }

  async function compartilhar() {
    const url = `${location.origin}/jogador/${meu.codigo}`;
    try {
      if (navigator.share) await navigator.share({ title: "Meu perfil no Passe LEVEL", url });
      else { await navigator.clipboard.writeText(url); notify("Link do perfil copiado"); }
    } catch { /* o cliente fechou o compartilhamento */ }
  }

  if (!meu) return erro ? html`<p role="alert" className="lc-form-notice error">${erro}</p>` : html`<p role="status">Carregando…</p>`;
  const nomeVisto = form.nomeExibicao.trim() || meu.nomeSugerido;
  const escolhida = form.moldura || meu.molduraAtual;
  return html`<form className="lc-profile-form lc-account-panel lc-perfil-jogador" onSubmit=${salvar}>
    <div className="lc-jogo-painel lc-perfil-jogador-previa" aria-live="polite">
      <${Moldura} chave=${escolhida} letra=${nomeVisto} tamanho=${132} nivel=${meu.nivelMaximo} />
      <div><small className="lc-bau-rotulo">Como os outros veem você</small><strong>${nomeVisto}</strong>
        <span>Nível mais alto: ${meu.nivelMaximo}</span></div>
    </div>
    ${erro ? html`<p role="alert" className="lc-form-notice error">${erro}</p>` : null}
    <label>Nome de exibição<input maxLength="24" autoComplete="nickname" placeholder=${meu.nomeSugerido}
      aria-describedby="nome-exibicao-ajuda" value=${form.nomeExibicao}
      onChange=${e => setForm({ ...form, nomeExibicao: e.target.value })} /></label>
    <p id="nome-exibicao-ajuda" className="lc-field-hint">Aparece no seu perfil e nas suas avaliações no lugar do nome do cadastro. De 3 a 24 caracteres; sem palavrões, ofensas ou nomes da loja. Em branco, aparece "${meu.nomeSugerido}".</p>
    <fieldset className="lc-perfil-molduras"><legend>Moldura</legend>
      <label data-ativa=${form.moldura === "" ? "true" : "false"}><input type="radio" name="moldura" value="" checked=${form.moldura === ""}
        onChange=${() => setForm({ ...form, moldura: "" })} /><span className="lc-perfil-auto" aria-hidden="true">Auto</span>
        <strong>Automática</strong><small>A melhor que você tiver</small></label>
      ${meu.molduras.map(m => html`<label key=${m.chave} data-ativa=${form.moldura === m.chave ? "true" : "false"} data-bloqueada=${m.conquistada ? "false" : "true"}>
        <input type="radio" name="moldura" value=${m.chave} disabled=${!m.conquistada} checked=${form.moldura === m.chave}
          onChange=${() => setForm({ ...form, moldura: m.chave })} />
        <${Moldura} chave=${m.chave} letra=${nomeVisto} tamanho=${56} />
        <strong>${m.nome}</strong><small>${m.conquistada ? RARIDADE[m.raridade] : `Libera no nível ${m.nivelMinimo}`}</small></label>`)}
    </fieldset>
    <label className="lc-check"><input type="checkbox" checked=${form.publico} onChange=${e => setForm({ ...form, publico: e.target.checked })} />
      Mostrar meu perfil de jogador para outras pessoas</label>
    <p className="lc-field-hint">Escondido, suas avaliações continuam na loja, só que sem o link para o perfil. O perfil mostra apenas nome de exibição, moldura, níveis, VIP e selos; nunca e-mail, CPF, endereço ou compras.</p>
    <div className="lc-perfil-jogador-acoes">
      <button type="submit" className="lc-btn lc-btn-primary" disabled=${salvando}>${salvando ? "Salvando…" : "Salvar"}</button>
      ${meu.publico ? html`<${AppLink} href=${`/jogador/${meu.codigo}`} className="lc-btn lc-btn-soft">Ver meu perfil<//>
        <button type="button" className="lc-btn lc-btn-soft" onClick=${compartilhar}>Compartilhar meu perfil</button>` : null}
    </div>
  </form>`;
}
