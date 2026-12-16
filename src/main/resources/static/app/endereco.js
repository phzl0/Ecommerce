import { useRef, useState } from "./vendor/react-bundle.js";
import { getJson, html } from "./common.js";

const FIELDS = {
  cep: ["CEP", 9, "postal-code"],
  endereco: ["Rua ou avenida", 120, "address-line1"],
  numero: ["Número", 20],
  complemento: ["Complemento (opcional)", 80, "address-line2"],
  bairro: ["Bairro", 80],
  cidade: ["Cidade", 80, "address-level2"],
  estado: ["UF", 2, "address-level1"],
};
const REQUIRED = {
  nome: "Informe quem vai receber.", telefone: "Informe um telefone para contato.", endereco: "Informe a rua ou avenida.",
  numero: "Informe o número. Se não tiver, escreva S/N.", bairro: "Informe o bairro.", cidade: "Informe a cidade.",
};
const UFS = "AC AL AP AM BA CE DF ES GO MA MT MS MG PA PB PR PE PI RJ RN RS RO RR SC SP SE TO".split(" ");

const digits = value => String(value || "").replace(/\D/g, "");
const maskCep = value => digits(value).slice(0, 8).replace(/^(\d{5})(\d)/, "$1-$2");

/** Erros por campo; objeto vazio quando está tudo certo. {@code contact}: também pede nome e telefone. */
export function addressErrors(form, contact = false) {
  const errors = {};
  if (contact) for (const field of ["nome", "telefone"]) if (!form[field]?.trim()) errors[field] = REQUIRED[field];
  if (contact && form.telefone?.trim() && digits(form.telefone).length < 10) errors.telefone = "Informe o telefone com DDD.";
  if (digits(form.cep).length !== 8) errors.cep = digits(form.cep) ? "O CEP tem 8 números." : "Informe o CEP.";
  for (const field of ["endereco", "numero", "bairro", "cidade"]) if (!form[field]?.trim()) errors[field] = REQUIRED[field];
  if (!UFS.includes((form.estado || "").trim().toUpperCase())) errors.estado = "Use a sigla, como SP.";
  return errors;
}

/** Leva a pessoa até o primeiro campo com erro, depois que a tela mostrar as mensagens. */
export function focusFirstError(container) {
  window.requestAnimationFrame(() => container?.querySelector('[aria-invalid="true"]')?.focus());
}

export const sameAddress = (a, b) => digits(a.cep) === digits(b.cep)
  && ["endereco", "numero", "complemento"].every(field => (a[field] || "").trim().toLowerCase() === (b[field] || "").trim().toLowerCase());

/** Campo com a mensagem de erro logo abaixo, anunciada pelo leitor de tela. */
export function Field({ name, label, error, inputRef, ...input }) {
  return html`<div className="lc-field"><label>${label}<input ...${input} ref=${inputRef} aria-invalid=${error ? "true" : undefined}
      aria-describedby=${error ? `erro-${name}` : undefined} /></label>
    ${error ? html`<small id=${`erro-${name}`} className="lc-field-error">${error}</small>` : null}</div>`;
}

/**
 * Campos do endereço. Com o CEP completo, rua, bairro, cidade e UF são preenchidos; o que a pessoa já
 * corrigiu à mão não é trocado. Se a busca falhar, tudo continua podendo ser digitado.
 */
export function AddressFields({ values, onChange, errors = {} }) {
  const [status, setStatus] = useState("");
  const edited = useRef(new Set());
  const lookup = useRef(0);
  const cepInput = useRef(null);
  const numberInput = useRef(null);

  async function changeCep(value) {
    const cep = maskCep(value), current = ++lookup.current;
    onChange({ cep });
    setStatus("");
    if (digits(cep).length !== 8 || digits(cep) === digits(values.cep)) return;
    edited.current.clear();
    setStatus("Buscando endereço…");
    try {
      const found = await getJson(`/api/cep/${digits(cep)}`);
      if (current !== lookup.current) return;
      if (!found?.uf) throw new Error();
      const patch = { endereco: found.logradouro || "", bairro: found.bairro || "", cidade: found.localidade || "", estado: found.uf };
      onChange(Object.fromEntries(Object.entries(patch).filter(([field]) => !edited.current.has(field))));
      setStatus(found.logradouro ? "Endereço encontrado. Confira e informe o número." : "Este CEP vale para a cidade toda. Informe a rua e o bairro.");
      if (document.activeElement === cepInput.current && found.logradouro) numberInput.current?.focus();
    } catch {
      if (current === lookup.current) setStatus("Não achamos este CEP. Confira os números ou preencha o endereço abaixo.");
    }
  }

  const field = name => {
    const [label, max, autocomplete] = FIELDS[name];
    return html`<${Field} key=${name} name=${name} label=${label} maxLength=${max} autoComplete=${autocomplete} error=${errors[name]}
      inputMode=${name === "cep" ? "numeric" : undefined} placeholder=${name === "cep" ? "00000-000" : undefined}
      inputRef=${name === "cep" ? cepInput : name === "numero" ? numberInput : undefined}
      value=${name === "cep" ? maskCep(values.cep) : values[name] || ""}
      onChange=${event => {
        if (name === "cep") { changeCep(event.target.value); return; }
        edited.current.add(name);
        onChange({ [name]: name === "estado" ? event.target.value.toUpperCase() : event.target.value });
      }} />`;
  };
  return html`
    <div className="lc-form-grid two lc-cep-row">${field("cep")}<p className="lc-checkout-note" role="status">${status}</p></div>
    <div className="lc-form-grid two">${["endereco", "numero", "complemento", "bairro", "cidade", "estado"].map(field)}</div>`;
}
