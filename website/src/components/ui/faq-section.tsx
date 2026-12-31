import { useState } from "react";
import { ArrowUpRight, ChevronDown, MessageCircle, ShieldCheck } from "lucide-react";

const QUESTIONS = [
  {
    question: "What is 6PIN?",
    answer:
      "6PIN is a messaging product in development, built around a simple idea: staying connected should not mean giving up control of your identity, conversations, shared files or trusted devices.",
  },
  {
    question: "Is 6PIN fully end-to-end encrypted today?",
    answer:
      "The Security Architecture section describes the protection we are working toward, including Signal Protocol foundations for message sessions. The full end-to-end encryption integration has not yet been completed and verified, so we do not present it as an already delivered guarantee.",
  },
  {
    question: "How will shared files be protected?",
    answer:
      "The target design uses AES-256-GCM to encrypt individual attachments, with file keys delivered through protected messaging sessions. Integrating and testing that protection in the actual file-sharing flow is still part of the work.",
  },
  {
    question: "Will I be able to use 6PIN on more than one device?",
    answer:
      "Reliable multi-device sessions, device registration and the ability to revoke a lost or untrusted device are part of the planned security architecture. We will confirm availability only after the complete flow has been implemented and tested.",
  },
  {
    question: "What happens if I lose my phone?",
    answer:
      "The recovery design is intended to separate ordinary account sign-in recovery from recovery of encryption keys. Encrypted backup and trusted-device recovery are planned, but should not be treated as available until they have been built and verified.",
  },
  {
    question: "Will push notifications show my private messages?",
    answer:
      "Our target is to use generic notifications that do not reveal message content. This behaviour still needs to be verified across the production notification flow before it can be described as a confirmed protection.",
  },
  {
    question: "Can I download 6PIN now?",
    answer:
      "6PIN is still being developed and a public release date has not been announced. We will update this site when an official version is ready.",
  },
];

const css = `
.faq{position:relative;overflow:hidden;padding:clamp(88px,10vw,140px) 24px;background:#fff;color:#20211d;border-top:1px solid #eeece6}
.faq:before{content:"";position:absolute;left:-350px;top:-380px;width:680px;height:680px;border:1px solid #efeee8;border-radius:50%;pointer-events:none}
.faq-shell{position:relative;z-index:1;max-width:1120px;margin:auto}
.faq-head{display:grid;grid-template-columns:minmax(0,1fr) minmax(230px,360px);gap:42px;align-items:end;margin-bottom:48px}
.faq-kicker{display:flex;align-items:center;gap:10px;color:#858276;font:600 10px "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}
.faq-kicker:before{content:"";width:7px;height:7px;border-radius:50%;background:#a6c66a;box-shadow:0 0 0 4px #e9efdc}
.faq-head h2{margin:19px 0 0;color:#24251f;font:500 clamp(48px,6vw,74px)/.92 "Newsreader",Georgia,serif;letter-spacing:-.065em}
.faq-head h2 em{color:#81916d;font-weight:400}
.faq-intro{margin:0 0 4px;color:#858177;font:400 12px/1.9 "DM Sans",sans-serif}
.faq-layout{display:grid;grid-template-columns:minmax(220px,.7fr) minmax(0,1.3fr);gap:clamp(32px,7vw,90px);align-items:start}
.faq-aside{position:sticky;top:24px;padding:25px;border:1px solid #eae9e1;border-radius:20px;background:#f7f6f1}
.faq-aside-mark{display:grid;place-items:center;width:42px;height:42px;border-radius:14px;background:#273128;color:#eff3e9}
.faq-aside h3{margin:20px 0 9px;color:#303229;font:500 27px/1.05 "Newsreader",Georgia,serif;letter-spacing:-.035em}
.faq-aside p{margin:0;color:#86857a;font:400 10px/1.8 "DM Sans",sans-serif}
.faq-aside-link{display:inline-flex;align-items:center;gap:8px;margin-top:19px;color:#5e714d;font:600 10px "DM Sans",sans-serif}
.faq-list{border-top:1px solid #e9e8e1}
.faq-item{border-bottom:1px solid #e9e8e1}
.faq-question{display:grid;grid-template-columns:34px minmax(0,1fr) 22px;align-items:center;gap:12px;width:100%;padding:20px 2px;border:0;background:transparent;text-align:left;cursor:pointer}
.faq-number{color:#a4a397;font:600 9px "DM Sans",sans-serif}
.faq-question strong{color:#303128;font:600 13px "DM Sans",sans-serif;letter-spacing:-.01em}
.faq-chevron{color:#8a927e;transition:transform .25s}
.faq-question[aria-expanded=true] .faq-chevron{transform:rotate(180deg)}
.faq-answer{display:grid;grid-template-rows:0fr;transition:grid-template-rows .3s ease}
.faq-answer.open{grid-template-rows:1fr}
.faq-answer-inner{overflow:hidden}
.faq-answer p{max-width:650px;margin:0;padding:0 38px 20px 48px;color:#858378;font:400 11px/1.85 "DM Sans",sans-serif}
.faq-bottom{display:flex;align-items:center;gap:9px;margin-top:22px;color:#929084;font:500 9px "DM Sans",sans-serif}
.faq-bottom svg{color:#87976e}
@media(max-width:850px){.faq-head{grid-template-columns:1fr;gap:17px}.faq-intro{max-width:580px}.faq-layout{grid-template-columns:1fr;gap:26px}.faq-aside{position:relative;top:auto;max-width:none;display:grid;grid-template-columns:42px 1fr;column-gap:15px;align-items:center}.faq-aside-mark{grid-row:1/3}.faq-aside h3{margin:0 0 5px}.faq-aside p{grid-column:2}.faq-aside-link{grid-column:2;margin-top:10px}}
@media(max-width:600px){.faq{padding:80px 19px}.faq-head{margin-bottom:32px}.faq-head h2{font-size:49px}.faq-aside{padding:18px}.faq-aside h3{font-size:24px}.faq-question{grid-template-columns:26px minmax(0,1fr) 20px;gap:9px;padding:17px 0}.faq-question strong{font-size:11px}.faq-answer p{padding:0 25px 18px 35px;font-size:10px}.faq-bottom{font-size:8px}}
@media(prefers-reduced-motion:reduce){.faq-chevron,.faq-answer{transition:none}}
`;

export default function FaqSection() {
  const [openIndex, setOpenIndex] = useState<number>(0);

  return (
    <section className="faq" id="faq" aria-labelledby="faq-title">
      <style>{css}</style>
      <div className="faq-shell">
        <header className="faq-head">
          <div>
            <div className="faq-kicker">Questions, answered</div>
            <h2 id="faq-title">Good questions.<br /><em>Clear answers.</em></h2>
          </div>
          <p className="faq-intro">
            Here is what to know about 6PIN, where the product is headed and what is
            still being built. We would rather be clear about progress than promise
            protections before they are ready.
          </p>
        </header>

        <div className="faq-layout">
          <aside className="faq-aside">
            <span className="faq-aside-mark"><MessageCircle size={19} /></span>
            <h3>Transparency is part of trust.</h3>
            <p>
              6PIN is in development. Our answers distinguish product direction from
              features that have already been implemented and verified.
            </p>
            <a className="faq-aside-link" href="#security-architecture">
              Explore our security approach <ArrowUpRight size={13} />
            </a>
          </aside>

          <div className="faq-list">
            {QUESTIONS.map((item, index) => {
              const isOpen = openIndex === index;
              const answerId = `faq-answer-${index}`;
              return (
                <div className="faq-item" key={item.question}>
                  <button
                    className="faq-question"
                    type="button"
                    aria-expanded={isOpen}
                    aria-controls={answerId}
                    onClick={() => setOpenIndex(isOpen ? -1 : index)}
                  >
                    <span className="faq-number">{String(index + 1).padStart(2, "0")}</span>
                    <strong>{item.question}</strong>
                    <ChevronDown className="faq-chevron" size={17} />
                  </button>
                  <div className={`faq-answer${isOpen ? " open" : ""}`} id={answerId} aria-hidden={!isOpen}>
                    <div className="faq-answer-inner"><p>{item.answer}</p></div>
                  </div>
                </div>
              );
            })}
          </div>
        </div>

        <div className="faq-bottom"><ShieldCheck size={14} /> Honest progress is better than a security promise without proof.</div>
      </div>
    </section>
  );
}
