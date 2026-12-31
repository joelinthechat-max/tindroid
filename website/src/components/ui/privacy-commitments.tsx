import { useState } from "react";
import {
  ArrowUpRight,
  Check,
  ChevronRight,
  Eye,
  FileLock,
  Fingerprint,
  LockKeyhole,
  ShieldCheck,
  Smartphone,
} from "lucide-react";
import type { LucideIcon } from "lucide-react";

type Principle = {
  id: string;
  number: string;
  title: string;
  short: string;
  headline: string;
  description: string;
  notes: string[];
  marker: string;
  icon: LucideIcon;
};

const PRINCIPLES: Principle[] = [
  {
    id: "choice",
    number: "01",
    title: "Your identity stays yours",
    short: "Reveal personal details intentionally.",
    headline: "You decide what people get to see.",
    description:
      "A profile should help people recognise you without forcing you to share your whole story. 6PIN is being shaped around clearer visibility choices and a smaller public footprint.",
    notes: [
      "Keep profile information intentional.",
      "Make visibility choices understandable.",
      "Avoid exposing details that are not needed.",
    ],
    marker: "Identity & visibility",
    icon: Fingerprint,
  },
  {
    id: "content",
    number: "02",
    title: "Private means private",
    short: "Treat messages and files with equal care.",
    headline: "A conversation does not stop at the message.",
    description:
      "Messages, photos and documents can all be personal. Our security direction is built around protecting conversations and extending that protection to the files shared inside them.",
    notes: [
      "Build toward end-to-end protected conversations.",
      "Encrypt attachments before they are shared.",
      "Limit access to the people meant to receive them.",
    ],
    marker: "Messages & shared files",
    icon: FileLock,
  },
  {
    id: "restraint",
    number: "03",
    title: "Ask for less",
    short: "Make data minimisation a product habit.",
    headline: "Your information is not a feature.",
    description:
      "Personal information should have a clear reason to be requested. We aim to make data collection deliberate, explain why information is needed, and avoid asking for details that do not serve the experience.",
    notes: [
      "Prefer the minimum information a feature needs.",
      "Explain permissions and information requests.",
      "Keep convenience from becoming unnecessary exposure.",
    ],
    marker: "Data minimisation",
    icon: Eye,
  },
  {
    id: "access",
    number: "04",
    title: "Respect every device",
    short: "Make access and recovery easier to understand.",
    headline: "You should know where your account lives.",
    description:
      "A lost phone should not leave you guessing. Our planned device controls include reviewing trusted devices, revoking access when needed, and keeping account recovery separate from recovery of encryption keys.",
    notes: [
      "Make trusted-device management clear.",
      "Plan for lost-device revocation.",
      "Keep account access and key recovery distinct.",
    ],
    marker: "Devices & recovery",
    icon: Smartphone,
  },
];

const css = `
.pc-section{position:relative;isolation:isolate;overflow:hidden;padding:clamp(90px,10vw,145px) 24px;background:#f4f2eb;color:#20221c;border-top:1px solid #e7e5dc}
.pc-section:before,.pc-section:after{content:"";position:absolute;z-index:-1;pointer-events:none;border:1px solid #dfe0d4;border-radius:50%}
.pc-section:before{width:780px;height:780px;left:-480px;top:-370px}
.pc-section:after{width:600px;height:600px;right:-340px;bottom:-410px;border-color:#e2e1d7}
.pc-shell{position:relative;z-index:1;max-width:1180px;margin:auto}
.pc-head{display:grid;grid-template-columns:minmax(0,1fr) minmax(240px,370px);align-items:end;gap:48px;margin-bottom:52px}
.pc-kicker{display:flex;align-items:center;gap:10px;color:#77796d;font:600 10px "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}
.pc-kicker:before{content:"";width:7px;height:7px;border-radius:50%;background:#a6c66a;box-shadow:0 0 0 4px #e5eadc}
.pc-head h2{margin:20px 0 0;color:#24261f;font:500 clamp(48px,6vw,76px)/.92 "Newsreader",Georgia,serif;letter-spacing:-.065em}
.pc-head h2 em{color:#7d8d69;font-weight:400}
.pc-intro{max-width:365px;margin:0 0 5px;color:#7e7d72;font:400 12px/1.9 "DM Sans",sans-serif}
.pc-workspace{display:grid;grid-template-columns:minmax(280px,.8fr) minmax(0,1.2fr);gap:clamp(30px,6vw,78px);align-items:stretch}
.pc-list{display:flex;flex-direction:column;gap:9px}
.pc-item{display:grid;grid-template-columns:42px minmax(0,1fr) 18px;align-items:center;gap:13px;width:100%;padding:15px 13px;border:1px solid #e2e1d8;border-radius:15px;background:#fbfaf6;color:#25271f;text-align:left;cursor:pointer;transition:transform .25s,border-color .25s,background .25s,box-shadow .25s}
.pc-item:hover{transform:translateX(4px);border-color:#bdc8a9;background:#fff}
.pc-item[aria-pressed=true]{border-color:#9eae83;background:#fff;box-shadow:0 12px 28px -24px #424b36,inset 3px 0 #83976b}
.pc-item-icon{display:grid;place-items:center;width:41px;height:41px;border:1px solid #e6e6dc;border-radius:12px;background:#f2f2e9;color:#778867;transition:background .25s,color .25s}
.pc-item[aria-pressed=true] .pc-item-icon{background:#e9efdf;border-color:#dbe4cf;color:#637a4d}
.pc-item-copy{display:flex;flex-direction:column;gap:5px;min-width:0}
.pc-item-copy strong{color:#34362e;font:600 12px "DM Sans",sans-serif}
.pc-item-copy small{color:#898a7f;font:400 9px/1.5 "DM Sans",sans-serif}
.pc-item-number{color:#a2a397;font:600 8px "DM Sans",sans-serif}
.pc-item-arrow{color:#71855b;opacity:0;transform:translateX(-4px);transition:.25s}
.pc-item[aria-pressed=true] .pc-item-arrow{opacity:1;transform:none}
.pc-list-foot{display:flex;align-items:center;gap:8px;margin:13px 0 0 4px;color:#88897e;font:500 9px "DM Sans",sans-serif}
.pc-list-foot svg{color:#84956c}
.pc-panel{position:relative;display:flex;flex-direction:column;min-height:500px;overflow:hidden;padding:28px;border:1px solid #d8dbcf;border-radius:27px;background:radial-gradient(ellipse at 78% 18%,#344235 0,#202b22 43%,#182119 78%);color:#f1f1e9;box-shadow:0 35px 85px -62px #252b20,inset 0 1px #ffffff18}
.pc-panel:before{content:"";position:absolute;inset:0;pointer-events:none;opacity:.38;background-image:radial-gradient(#d5e2c524 .7px,transparent .7px);background-size:19px 19px;mask-image:radial-gradient(ellipse at 70% 42%,#000,transparent 78%)}
.pc-panel-glow{position:absolute;right:5%;top:7%;width:250px;height:250px;border-radius:50%;background:#b7d48b18;filter:blur(75px);pointer-events:none}
.pc-panel-top{position:relative;z-index:1;display:flex;align-items:center;justify-content:space-between;gap:12px}
.pc-panel-label{display:flex;align-items:center;gap:8px;color:#aebba4;font:600 8px "DM Sans",sans-serif;letter-spacing:.15em;text-transform:uppercase}
.pc-panel-label i{width:6px;height:6px;border-radius:50%;background:#b8d18b;box-shadow:0 0 10px #b8d18b}
.pc-panel-number{color:#859382;font:500 9px "DM Sans",sans-serif;letter-spacing:.12em}
.pc-art{position:relative;z-index:1;display:grid;place-items:center;min-height:205px;margin:8px 0 6px}
.pc-orbit{position:absolute;width:190px;height:190px;border:1px solid #c6d7b51f;border-radius:50%;animation:pc-spin 34s linear infinite}
.pc-orbit:before,.pc-orbit:after{content:"";position:absolute;width:7px;height:7px;border-radius:50%;background:#c1d69d;box-shadow:0 0 13px #b9d68c}
.pc-orbit:before{left:13%;top:20%}.pc-orbit:after{right:7%;bottom:24%;width:5px;height:5px;background:#a8b9d0}
.pc-orbit.two{width:145px;height:145px;border-style:dashed;border-color:#c6d7b52b;animation-direction:reverse;animation-duration:48s}
.pc-core{position:relative;z-index:2;display:grid;place-items:center;width:88px;height:88px;border:1px solid #c7d9b46b;border-radius:27px;background:linear-gradient(145deg,#405340,#1c2a20);color:#d4e6bd;box-shadow:0 0 0 11px #b8d18b0a,0 0 0 25px #b8d18b06,0 0 58px #b8d18b22,inset 0 1px #ffffff24;transform:rotate(45deg);animation:pc-pulse 5.5s ease-in-out infinite}
.pc-core svg{transform:rotate(-45deg)}
.pc-node{position:absolute;z-index:3;display:flex;align-items:center;gap:7px;padding:8px 10px;border:1px solid #ffffff1a;border-radius:10px;background:#17221aeb;color:#c0ccba;font:500 7px "DM Sans",sans-serif;box-shadow:0 8px 25px -15px #000;backdrop-filter:blur(10px)}
.pc-node svg{color:#c4d8a6}.pc-node.a{left:calc(50% - 178px);top:24px}.pc-node.b{right:calc(50% - 174px);top:35px}.pc-node.c{left:calc(50% - 178px);bottom:22px}.pc-node.d{right:calc(50% - 174px);bottom:28px}
.pc-copy{position:relative;z-index:1;animation:pc-enter .4s both}
.pc-copy h3{margin:7px 0 10px;color:#f3f3ec;font:500 clamp(29px,3vw,39px)/1 "Newsreader",Georgia,serif;letter-spacing:-.045em}
.pc-copy>p{max-width:660px;margin:0;color:#aab6a7;font:400 10px/1.85 "DM Sans",sans-serif}
.pc-notes{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:9px;margin-top:20px}
.pc-note{display:flex;align-items:flex-start;gap:7px;min-height:61px;padding:10px;border:1px solid #ffffff16;border-radius:11px;background:#ffffff07;color:#c1cabb;font:500 8px/1.6 "DM Sans",sans-serif}
.pc-note svg{flex:none;margin-top:1px;color:#bfd59e}
.pc-panel-bottom{position:relative;z-index:1;display:flex;align-items:center;justify-content:space-between;gap:14px;margin-top:auto;padding-top:17px;border-top:1px solid #ffffff14}
.pc-marker{display:flex;align-items:center;gap:8px;color:#91a08b;font:500 8px "DM Sans",sans-serif;letter-spacing:.08em;text-transform:uppercase}
.pc-marker svg{color:#c0d69f}
.pc-progress{display:flex;align-items:center;gap:5px}.pc-progress i{display:block;width:18px;height:3px;border-radius:4px;background:#ffffff25;transition:width .25s,background .25s}.pc-progress i.active{width:27px;background:#b8d18b}
.pc-disclosure{display:flex;align-items:flex-start;gap:12px;margin-top:21px;padding:16px 17px;border:1px solid #d7ddcb;border-radius:14px;background:#eeefe7;color:#777d70;font:400 9px/1.75 "DM Sans",sans-serif}
.pc-disclosure svg{flex:none;margin-top:1px;color:#788c60}
.pc-disclosure strong{color:#515b48;font-weight:600}
.pc-bottomline{display:flex;justify-content:space-between;align-items:center;gap:18px;margin-top:25px;color:#929186;font:500 8px "DM Sans",sans-serif;letter-spacing:.12em;text-transform:uppercase}
.pc-bottomline span{display:flex;align-items:center;gap:8px}.pc-bottomline i{display:block;width:22px;height:1px;background:#a5b38d}
@keyframes pc-spin{to{transform:rotate(360deg)}}
@keyframes pc-pulse{0%,100%{box-shadow:0 0 0 11px #b8d18b0a,0 0 0 25px #b8d18b06,0 0 58px #b8d18b22,inset 0 1px #ffffff24}50%{box-shadow:0 0 0 14px #b8d18b0d,0 0 0 31px #b8d18b08,0 0 78px #b8d18b32,inset 0 1px #ffffff31}}
@keyframes pc-enter{from{opacity:0;transform:translateY(10px)}to{opacity:1;transform:translateY(0)}}
@media(max-width:900px){.pc-head{grid-template-columns:1fr;gap:18px}.pc-intro{max-width:540px}.pc-workspace{grid-template-columns:1fr;gap:24px}.pc-list{display:grid;grid-template-columns:repeat(2,minmax(0,1fr))}.pc-list-foot{grid-column:1/-1}.pc-panel{min-height:485px}}
@media(max-width:600px){.pc-section{padding:82px 19px}.pc-head{margin-bottom:34px}.pc-head h2{font-size:48px}.pc-list{grid-template-columns:1fr;gap:7px}.pc-item{padding:12px}.pc-panel{min-height:530px;padding:20px;border-radius:21px}.pc-art{min-height:185px}.pc-orbit{width:165px;height:165px}.pc-orbit.two{width:125px;height:125px}.pc-node{font-size:6px;padding:7px 8px}.pc-node.a{left:calc(50% - 151px);top:17px}.pc-node.b{right:calc(50% - 151px);top:27px}.pc-node.c{left:calc(50% - 151px);bottom:19px}.pc-node.d{right:calc(50% - 151px);bottom:23px}.pc-copy h3{font-size:31px}.pc-notes{grid-template-columns:1fr;gap:6px;margin-top:15px}.pc-note{min-height:0;padding:8px 10px}.pc-disclosure{font-size:8px}.pc-bottomline{font-size:7px}}
@media(prefers-reduced-motion:reduce){.pc-orbit,.pc-core{animation:none}.pc-item,.pc-progress i{transition:none}.pc-copy{animation:none}}
`;

export default function PrivacyCommitments() {
  const [active, setActive] = useState(0);
  const current = PRINCIPLES[active];
  const ActiveIcon = current.icon;

  return (
    <section className="pc-section" id="privacy-commitments">
      <style>{css}</style>
      <div className="pc-shell">
        <header className="pc-head">
          <div>
            <div className="pc-kicker">The 6PIN commitment</div>
            <h2>Privacy should shape<br /> <em>every decision.</em></h2>
          </div>
          <p className="pc-intro">
            Trust is earned through the choices behind a product. These are the principles
            we want every 6PIN feature to answer to — and the standards we intend to make
            visible as the product develops.
          </p>
        </header>

        <div className="pc-workspace">
          <div className="pc-list" role="group" aria-label="6PIN privacy commitments">
            {PRINCIPLES.map((item, index) => {
              const Icon = item.icon;
              return (
                <button
                  className="pc-item"
                  type="button"
                  key={item.id}
                  aria-pressed={active === index}
                  onClick={() => setActive(index)}
                >
                  <span className="pc-item-icon"><Icon size={18} strokeWidth={1.7} /></span>
                  <span className="pc-item-copy">
                    <strong>{item.title}</strong>
                    <small>{item.short}</small>
                  </span>
                  <span className="pc-item-number">{item.number}</span>
                  <ChevronRight className="pc-item-arrow" size={16} />
                </button>
              );
            })}
            <div className="pc-list-foot">
              <ShieldCheck size={14} />
              Principles that guide product decisions
            </div>
          </div>

          <article className="pc-panel">
            <div className="pc-panel-glow" />
            <div className="pc-panel-top">
              <span className="pc-panel-label"><i /> Our standard</span>
              <span className="pc-panel-number">{current.number} / 04</span>
            </div>

            <div className="pc-art" aria-hidden="true">
              <div className="pc-orbit" />
              <div className="pc-orbit two" />
              <div className="pc-node a"><Fingerprint size={12} /> Identity</div>
              <div className="pc-node b"><LockKeyhole size={12} /> Private by design</div>
              <div className="pc-node c"><Eye size={12} /> User choice</div>
              <div className="pc-node d"><Smartphone size={12} /> Trusted access</div>
              <div className="pc-core"><ActiveIcon size={34} strokeWidth={1.55} /></div>
            </div>

            <div className="pc-copy" key={current.id}>
              <div className="pc-panel-label">{current.marker}</div>
              <h3>{current.headline}</h3>
              <p>{current.description}</p>
              <div className="pc-notes">
                {current.notes.map((note) => (
                  <div className="pc-note" key={note}>
                    <Check size={13} />
                    <span>{note}</span>
                  </div>
                ))}
              </div>
            </div>

            <div className="pc-panel-bottom">
              <span className="pc-marker"><ShieldCheck size={13} /> A product principle</span>
              <div className="pc-progress" aria-label={`Commitment ${active + 1} of 4`}>
                {PRINCIPLES.map((item, index) => (
                  <i className={active === index ? "active" : ""} key={item.id} />
                ))}
              </div>
            </div>
          </article>
        </div>

        <div className="pc-disclosure">
          <ShieldCheck size={16} />
          <span><strong>Transparency matters.</strong> These commitments describe the standards guiding 6PIN's design and development. They are not a claim that every security control is already implemented or independently verified. We will make implementation status clear as each protection is built and tested.</span>
        </div>

        <div className="pc-bottomline">
          <span><i /> Choice. Clarity. Control.</span>
          <span>Built around people, not data.</span>
        </div>
      </div>
    </section>
  );
}
