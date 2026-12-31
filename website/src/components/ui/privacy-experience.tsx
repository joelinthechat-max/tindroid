import { useState } from "react";
import {
  Fingerprint,
  MessageCircle,
  FileText,
  Smartphone,
  ShieldCheck,
  ArrowUpRight,
  Check,
  LockKeyhole,
} from "lucide-react";

type PrivacyArea = "identity" | "conversations" | "files" | "devices";

const AREAS: {
  id: PrivacyArea;
  number: string;
  label: string;
  short: string;
  title: string;
  description: string;
  principle: string;
  icon: typeof Fingerprint;
}[] = [
  {
    id: "identity",
    number: "01",
    label: "Identity",
    short: "Your details. Your call.",
    title: "Reveal only what you choose.",
    description:
      "Your profile should not tell your whole story to everyone. 6PIN is designed around clearer visibility choices and less unnecessary exposure of personal details.",
    principle: "Personal information stays under your control",
    icon: Fingerprint,
  },
  {
    id: "conversations",
    number: "02",
    label: "Conversations",
    short: "Private by design.",
    title: "Your conversations deserve care.",
    description:
      "Private communication is the foundation, not an add-on. Our security direction includes Signal Protocol-based sessions and strong protection for one-to-one and group conversations.",
    principle: "End-to-end encryption is a core security goal",
    icon: MessageCircle,
  },
  {
    id: "files",
    number: "03",
    label: "Files",
    short: "Keep sharing personal.",
    title: "A file is part of the conversation.",
    description:
      "Photos and documents can be just as personal as messages. 6PIN's planned file protection uses encrypted attachments and access limited to the people meant to receive them.",
    principle: "Attachment encryption is part of the security roadmap",
    icon: FileText,
  },
  {
    id: "devices",
    number: "04",
    label: "Devices",
    short: "Access you can manage.",
    title: "Your devices. Your decision.",
    description:
      "Your account should give you a clear way to manage trusted devices, revoke access when a phone is lost, and plan recovery without confusing it with message-key recovery.",
    principle: "Trusted-device control and recovery are design priorities",
    icon: Smartphone,
  },
];

const css = `
.pv-section{position:relative;isolation:isolate;overflow:hidden;padding:clamp(92px,10vw,142px) 24px;background:#090b10;color:#f4f2eb;border-top:1px solid #171b22}
.pv-section:before,.pv-section:after{content:"";position:absolute;z-index:-1;pointer-events:none;border-radius:50%;filter:blur(1px)}
.pv-section:before{width:680px;height:680px;left:-390px;top:3%;border:1px solid #b5c88a12;box-shadow:0 0 100px #a6c66a0a}
.pv-section:after{width:560px;height:560px;right:-330px;bottom:-30%;border:1px solid #9eb7ed13}
.pv-shell{max-width:1180px;margin:auto;position:relative;z-index:1}
.pv-heading{text-align:center;max-width:780px;margin:0 auto 62px}
.pv-kicker{display:inline-flex;align-items:center;gap:9px;padding:8px 12px;border:1px solid #ffffff18;border-radius:30px;background:#ffffff08;color:#b9c49f;font:600 9px/1 "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}
.pv-kicker i{width:6px;height:6px;border-radius:50%;background:#b2d27d;box-shadow:0 0 13px #b2d27d}
.pv-heading h2{margin:22px 0 15px;color:#f4f2eb;font:500 clamp(45px,5.2vw,72px)/.96 "Newsreader",Georgia,serif;letter-spacing:-.06em}
.pv-heading h2 em{color:#b5c995;font-weight:400}
.pv-heading>p:last-child{max-width:550px;margin:auto;color:#9399a4;font:400 13px/1.85 "DM Sans",sans-serif}
.pv-workspace{display:grid;grid-template-columns:minmax(260px,.82fr) minmax(480px,1.18fr);align-items:center;gap:clamp(35px,6vw,90px)}
.pv-copy{min-width:0}
.pv-copy-top{display:flex;align-items:center;gap:10px;margin-bottom:18px;color:#777f8d;font:600 9px/1 "DM Sans",sans-serif;letter-spacing:.16em;text-transform:uppercase}
.pv-copy-top:before{content:"";width:22px;height:1px;background:#a9c17e}
.pv-selector-list{display:flex;flex-direction:column;gap:9px}
.pv-selector{width:100%;position:relative;display:flex;align-items:center;gap:14px;padding:15px 16px;border:1px solid #ffffff10;border-radius:15px;background:#ffffff04;color:#f1f0ea;text-align:left;cursor:pointer;transition:background .3s,border-color .3s,transform .3s,box-shadow .3s}
.pv-selector:hover{transform:translateX(4px);border-color:#b7cb8b55;background:#ffffff0b}
.pv-selector[aria-pressed="true"]{border-color:#a9c17e70;background:linear-gradient(105deg,#a9c17e18,#ffffff08);box-shadow:0 0 35px #a9c17e0d,inset 3px 0 #b4cf85}
.pv-selector-icon{display:grid;place-items:center;flex:0 0 40px;width:40px;height:40px;border:1px solid #ffffff13;border-radius:12px;background:#ffffff09;color:#9eaa8c;transition:background .3s,color .3s,box-shadow .3s}
.pv-selector[aria-pressed="true"] .pv-selector-icon{background:#b5cd8d20;color:#c6dda0;box-shadow:0 0 25px #b4d18116}
.pv-selector-copy{display:flex;flex:1;flex-direction:column;gap:5px;min-width:0}
.pv-selector-copy b{font:600 12px "DM Sans",sans-serif;letter-spacing:-.01em}
.pv-selector-copy small{color:#87909c;font:400 10px "DM Sans",sans-serif}
.pv-selector-number{align-self:flex-start;color:#6e7784;font:500 9px "DM Sans",sans-serif;letter-spacing:.08em}
.pv-detail{position:relative;margin-top:24px;padding:23px 22px 21px;border:1px solid #ffffff17;border-radius:18px;background:linear-gradient(145deg,#171c25e8,#10141bef);box-shadow:0 22px 60px -40px #000}
.pv-detail:before{content:"";position:absolute;left:20px;right:20px;top:0;height:1px;background:linear-gradient(90deg,transparent,#c3d99a88,transparent)}
.pv-detail-label{display:flex;align-items:center;gap:8px;color:#b3c596;font:600 8px "DM Sans",sans-serif;letter-spacing:.16em;text-transform:uppercase}
.pv-detail-label span{width:5px;height:5px;border-radius:50%;background:#b8d888;box-shadow:0 0 10px #b8d888}
.pv-detail h3{margin:14px 0 9px;color:#f1efe8;font:500 31px/.98 "Newsreader",Georgia,serif;letter-spacing:-.04em}
.pv-detail p{margin:0;color:#9aa2ad;font:400 10px/1.8 "DM Sans",sans-serif}
.pv-principle{display:flex;align-items:flex-start;gap:8px;margin-top:16px;padding-top:14px;border-top:1px solid #ffffff12;color:#c3cbb5;font:500 9px/1.5 "DM Sans",sans-serif}
.pv-principle svg{flex:none;margin-top:1px;color:#b5d18b}
.pv-visual{position:relative;display:grid;place-items:center;min-height:610px;overflow:hidden;border:1px solid #ffffff12;border-radius:30px;background:radial-gradient(ellipse at 50% 48%,#26313a 0,#141b24 35%,#0e131a 68%,#0b0e14 100%);box-shadow:inset 0 1px #ffffff08,0 35px 90px -70px #000}
.pv-visual:before{content:"";position:absolute;inset:0;opacity:.34;background-image:radial-gradient(#9eacb81a .8px,transparent .8px);background-size:23px 23px;mask-image:radial-gradient(ellipse at center,#000 0,transparent 74%)}
.pv-visual-glow{position:absolute;width:340px;height:340px;border-radius:50%;background:#9bbd7140;filter:blur(95px);animation:pv-glow 6s ease-in-out infinite}
.pv-grid-lines{position:absolute;inset:0;opacity:.32;background:linear-gradient(90deg,transparent 49.9%,#ffffff12 50%,transparent 50.1%),linear-gradient(transparent 49.9%,#ffffff12 50%,transparent 50.1%);mask-image:radial-gradient(ellipse at center,#000 0,transparent 72%)}
.pv-orbit{position:absolute;left:50%;top:48%;border:1px solid #d1e0ba21;border-radius:50%;transform:translate(-50%,-50%) rotate(-18deg)}
.pv-orbit-one{width:350px;height:350px;animation:pv-spin 34s linear infinite}
.pv-orbit-two{width:475px;height:475px;border-style:dashed;border-color:#d8e6c41b;animation:pv-spin-reverse 52s linear infinite}
.pv-orbit-three{width:585px;height:585px;border-color:#ffffff0d;transform:translate(-50%,-50%) rotate(63deg)}
.pv-orbit:before,.pv-orbit:after{content:"";position:absolute;width:7px;height:7px;border-radius:50%;background:#c3d99a;box-shadow:0 0 15px #c3d99a}
.pv-orbit-one:before{left:14%;top:18%}
.pv-orbit-two:after{right:9%;bottom:22%;width:5px;height:5px;background:#a9c3f0;box-shadow:0 0 14px #a9c3f0}
.pv-center{position:relative;z-index:2;display:grid;place-items:center;width:184px;height:184px;border:1px solid #d6e6bd52;border-radius:50%;background:radial-gradient(circle at 50% 38%,#394a3a 0,#1a2827 46%,#111b20 76%);box-shadow:0 0 0 12px #a9c17e08,0 0 0 35px #a9c17e05,0 0 80px #a6c66a23,inset 0 0 35px #b5d78b14;animation:pv-core-pulse 5s ease-in-out infinite}
.pv-center:before,.pv-center:after{content:"";position:absolute;inset:-18px;border:1px solid #bfd99a20;border-radius:50%;animation:pv-ripple 4.6s ease-out infinite}
.pv-center:after{animation-delay:2.3s}
.pv-center-inner{display:flex;flex-direction:column;align-items:center;gap:9px}
.pv-center-mark{display:grid;place-items:center;width:66px;height:66px;border:1px solid #e1edcf4d;border-radius:22px;background:linear-gradient(145deg,#a6c66a3a,#d8e9bb0b);color:#d9eabb;box-shadow:0 8px 30px #a6c66a20;transform:rotate(45deg)}
.pv-center-mark svg{transform:rotate(-45deg);filter:drop-shadow(0 0 9px #b6d58d55)}
.pv-center-word{color:#eef3e6;font:700 14px "DM Sans",sans-serif;letter-spacing:.2em}
.pv-center-sub{color:#9daa8c;font:500 7px "DM Sans",sans-serif;letter-spacing:.19em;text-transform:uppercase}
.pv-node{position:absolute;z-index:4;display:flex;align-items:center;gap:9px;min-width:128px;padding:11px 13px;border:1px solid #ffffff20;border-radius:13px;background:#161e28e8;color:#e7e9e2;box-shadow:0 13px 30px -18px #000;backdrop-filter:blur(12px);cursor:pointer;transition:transform .3s,border-color .3s,background .3s,box-shadow .3s}
.pv-node:hover{transform:translateY(-4px) scale(1.035);border-color:#c4db9c90}
.pv-node[aria-pressed="true"]{border-color:#c0dc91a6;background:#26352ceF;box-shadow:0 0 30px #a6c66a22,0 13px 30px -18px #000}
.pv-node-icon{display:grid;place-items:center;width:28px;height:28px;border-radius:9px;background:#ffffff0b;color:#b9d68c}
.pv-node-label{display:flex;flex-direction:column;gap:3px;text-align:left}
.pv-node-label b{font:600 9px "DM Sans",sans-serif}
.pv-node-label small{color:#89949f;font:400 7px "DM Sans",sans-serif}
.pv-node-identity{left:7%;top:17%;animation:pv-node-float 6s ease-in-out infinite}
.pv-node-conversations{right:5%;top:24%;animation:pv-node-float 6.6s ease-in-out -1.4s infinite}
.pv-node-files{left:6%;bottom:20%;animation:pv-node-float 7s ease-in-out -2.5s infinite}
.pv-node-devices{right:6%;bottom:15%;animation:pv-node-float 6.2s ease-in-out -3s infinite}
.pv-status{position:absolute;left:22px;right:22px;bottom:18px;display:flex;align-items:center;justify-content:space-between;gap:10px;color:#89939d;font:500 8px "DM Sans",sans-serif;letter-spacing:.08em;text-transform:uppercase}
.pv-status-left{display:flex;align-items:center;gap:8px}
.pv-status-dot{width:6px;height:6px;border-radius:50%;background:#afcd80;box-shadow:0 0 10px #afcd80;animation:pv-status-blink 2s ease-in-out infinite}
.pv-status-right{color:#687481}
.pv-disclaimer{max-width:990px;margin:24px auto 0;display:flex;align-items:flex-start;gap:10px;padding:14px 16px;border:1px solid #ffffff0e;border-radius:13px;background:#ffffff05;color:#7f8993;font:400 9px/1.7 "DM Sans",sans-serif}
.pv-disclaimer svg{flex:none;color:#a8c186;margin-top:1px}
@keyframes pv-spin{to{transform:translate(-50%,-50%) rotate(342deg)}}
@keyframes pv-spin-reverse{to{transform:translate(-50%,-50%) rotate(-378deg)}}
@keyframes pv-core-pulse{0%,100%{box-shadow:0 0 0 12px #a9c17e08,0 0 0 35px #a9c17e05,0 0 80px #a6c66a23,inset 0 0 35px #b5d78b14}50%{box-shadow:0 0 0 17px #a9c17e0c,0 0 0 46px #a9c17e07,0 0 110px #a6c66a42,inset 0 0 48px #b5d78b22}}
@keyframes pv-ripple{0%{transform:scale(.9);opacity:.65}100%{transform:scale(1.32);opacity:0}}
@keyframes pv-glow{0%,100%{transform:scale(.85);opacity:.5}50%{transform:scale(1.15);opacity:.85}}
@keyframes pv-node-float{0%,100%{translate:0 0}50%{translate:0 -9px}}
@keyframes pv-status-blink{0%,100%{opacity:1}50%{opacity:.35}}
@media(max-width:980px){.pv-workspace{grid-template-columns:1fr;gap:32px}.pv-copy{max-width:680px;margin:auto;width:100%}.pv-visual{min-height:590px}.pv-selector-list{display:grid;grid-template-columns:repeat(2,minmax(0,1fr))}.pv-selector{padding:13px}.pv-detail{margin-top:18px}}
@media(max-width:620px){.pv-section{padding:82px 18px}.pv-heading{margin-bottom:38px}.pv-heading h2{font-size:clamp(43px,12vw,58px)}.pv-heading>p:last-child{font-size:11px}.pv-workspace{gap:26px}.pv-selector-list{gap:7px}.pv-selector{gap:9px;padding:11px 9px;border-radius:12px}.pv-selector-icon{flex-basis:32px;width:32px;height:32px}.pv-selector-copy b{font-size:10px}.pv-selector-copy small{font-size:8px}.pv-selector-number{font-size:7px}.pv-detail{padding:20px 18px}.pv-detail h3{font-size:27px}.pv-visual{min-height:465px;border-radius:22px}.pv-orbit-one{width:245px;height:245px}.pv-orbit-two{width:330px;height:330px}.pv-orbit-three{width:405px;height:405px}.pv-center{width:138px;height:138px}.pv-center-mark{width:52px;height:52px;border-radius:17px}.pv-center-mark svg{width:25px}.pv-center-word{font-size:12px}.pv-node{min-width:0;padding:8px 9px;gap:6px;border-radius:10px}.pv-node-icon{width:23px;height:23px}.pv-node-icon svg{width:13px}.pv-node-label b{font-size:8px}.pv-node-label small{font-size:6px}.pv-node-identity{left:3%;top:15%}.pv-node-conversations{right:2%;top:24%}.pv-node-files{left:2%;bottom:22%}.pv-node-devices{right:3%;bottom:16%}.pv-status{left:13px;right:13px;bottom:13px;font-size:6px}.pv-disclaimer{font-size:8px;padding:12px}}
@media(prefers-reduced-motion:reduce){.pv-section:before,.pv-section:after,.pv-visual-glow,.pv-orbit,.pv-center,.pv-center:before,.pv-center:after,.pv-node,.pv-status-dot{animation:none!important;transition:none!important}.pv-selector,.pv-node{scroll-behavior:auto}}
`;

export default function PrivacyExperience() {
  const [selected, setSelected] = useState<PrivacyArea>("identity");
  const active = AREAS.find((area) => area.id === selected) ?? AREAS[0];

  return (
    <>
      <style>{css}</style>
      <section className="pv-section" id="privacy" aria-labelledby="pv-title">
        <div className="pv-shell">
          <header className="pv-heading">
            <span className="pv-kicker"><i /> The 6PIN approach</span>
            <h2 id="pv-title">Your private world.<br /><em>In your hands.</em></h2>
            <p>
              Privacy is bigger than a lock icon. It is the choices you make about
              your identity, the people you talk to, what you share and where you connect.
            </p>
          </header>

          <div className="pv-workspace">
            <div className="pv-copy">
              <div className="pv-copy-top">Explore what matters</div>
              <div className="pv-selector-list" role="group" aria-label="Privacy areas">
                {AREAS.map((area) => {
                  const Icon = area.icon;
                  return (
                    <button
                      key={area.id}
                      className="pv-selector"
                      type="button"
                      aria-pressed={selected === area.id}
                      onClick={() => setSelected(area.id)}
                    >
                      <span className="pv-selector-icon"><Icon size={17} /></span>
                      <span className="pv-selector-copy">
                        <b>{area.label}</b>
                        <small>{area.short}</small>
                      </span>
                      <span className="pv-selector-number">{area.number}</span>
                    </button>
                  );
                })}
              </div>

              <div className="pv-detail" aria-live="polite" key={active.id}>
                <div className="pv-detail-label"><span /> Selected focus / {active.label}</div>
                <h3>{active.title}</h3>
                <p>{active.description}</p>
                <div className="pv-principle"><Check size={13} /> {active.principle}</div>
              </div>
            </div>

            <div className="pv-visual" aria-label="Interactive 6PIN privacy illustration">
              <div className="pv-visual-glow" />
              <div className="pv-grid-lines" />
              <div className="pv-orbit pv-orbit-one" />
              <div className="pv-orbit pv-orbit-two" />
              <div className="pv-orbit pv-orbit-three" />
              <div className="pv-center">
                <div className="pv-center-inner">
                  <span className="pv-center-mark"><ShieldCheck size={32} /></span>
                  <span className="pv-center-word">6PIN</span>
                  <span className="pv-center-sub">Privacy by principle</span>
                </div>
              </div>

              {AREAS.map((area) => {
                const Icon = area.icon;
                return (
                  <button
                    key={area.id}
                    type="button"
                    className={`pv-node pv-node-${area.id}`}
                    aria-pressed={selected === area.id}
                    onClick={() => setSelected(area.id)}
                    aria-label={`Explore ${area.label}`}
                  >
                    <span className="pv-node-icon"><Icon size={15} /></span>
                    <span className="pv-node-label">
                      <b>{area.label}</b>
                      <small>{area.number} / 04</small>
                    </span>
                  </button>
                );
              })}

              <div className="pv-status">
                <span className="pv-status-left"><i className="pv-status-dot" /> 6PIN privacy principles</span>
                <span className="pv-status-right">Explore · Select an orbit</span>
              </div>
            </div>
          </div>

          <div className="pv-disclaimer">
            <LockKeyhole size={13} />
            <span>
              6PIN's security architecture is being implemented and verified in stages.
              The areas shown here describe our product principles and security direction;
              protections will only be presented as active after implementation and testing.
            </span>
          </div>
        </div>
      </section>
    </>
  );
}
