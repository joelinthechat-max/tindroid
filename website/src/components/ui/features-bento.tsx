
import { useEffect, useRef, type CSSProperties, type PointerEvent as ReactPointerEvent } from "react";

import {
  Check,
  Eye,
  FileText,
  LockKeyhole,
  MessageCircle,
  ShieldCheck,
  Users,
} from "lucide-react";

const styles = `
.fb-section{position:relative;overflow:hidden;padding:clamp(88px,10vw,142px) 24px;background:#fbfaf7;color:#171715;border-top:1px solid #eeece6}
.fb-section:before{content:"";position:absolute;width:620px;height:620px;right:-360px;top:4%;border:1px solid #eeece6;border-radius:50%;pointer-events:none}
.fb-shell{position:relative;z-index:1;max-width:1180px;margin:0 auto}
.fb-heading-row{display:flex;align-items:end;justify-content:space-between;gap:36px;margin:0 auto 48px}
.fb-heading{max-width:650px}
.fb-eyebrow{display:flex;align-items:center;gap:10px;color:#858177;font:600 10px/1.2 "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}
.fb-eyebrow:before{content:"";width:7px;height:7px;border-radius:50%;background:#a6c66a;box-shadow:0 0 0 4px #e9efdc}
.fb-heading h2{max-width:650px;margin:20px 0 14px;color:#171715;font:500 clamp(46px,5.4vw,72px)/.94 "Newsreader",Georgia,serif;letter-spacing:-.06em}
.fb-heading>p:last-child{max-width:510px;margin:0;color:#858177;font:400 14px/1.8 "DM Sans",sans-serif}
.fb-note{display:flex;align-items:center;gap:12px;max-width:220px;padding:0 0 8px;color:#77736a;font:400 11px/1.65 "DM Sans",sans-serif}
.fb-note-mark{display:grid;place-items:center;flex:0 0 34px;width:34px;height:34px;border:1px solid #e7e4dc;border-radius:50%;background:#fffefa;color:#5f5a50}
.fb-grid{display:grid;grid-template-columns:repeat(12,minmax(0,1fr));grid-template-rows:minmax(238px,auto) minmax(238px,auto) minmax(210px,auto);gap:15px}
.fb-card{position:relative;min-width:0;overflow:hidden;padding:27px;border:1px solid #ece9e1;border-radius:22px;background:#fffefa;box-shadow:0 14px 34px -32px #39362c70;transition:transform .35s ease,box-shadow .35s ease,border-color .35s ease}
.fb-card:hover{transform:translateY(-4px);border-color:#dedacf;box-shadow:0 22px 44px -34px #39362c80}
.fb-card-main{grid-column:1/span 7;grid-row:1/span 2;min-height:490px;padding:34px;background:radial-gradient(ellipse at 82% 80%,#e7e3d8 0,transparent 48%),linear-gradient(145deg,#f4f2ec 0%,#efede6 100%)}
.fb-card-profile{grid-column:8/span 5;grid-row:1}
.fb-card-files{grid-column:8/span 5;grid-row:2}
.fb-card-people{grid-column:1/span 6;grid-row:3}
.fb-card-calm{grid-column:7/span 6;grid-row:3}
.fb-card-meta{display:flex;align-items:center;justify-content:space-between;gap:10px;color:#969187;font:600 9px/1.2 "DM Sans",sans-serif;letter-spacing:.13em;text-transform:uppercase}
.fb-index{color:#aaa69c}
.fb-pill{display:inline-flex;align-items:center;gap:7px;width:fit-content;padding:7px 10px;border:1px solid #e4e0d6;border-radius:20px;background:#fffefa9c;color:#777268;font:600 9px/1 "DM Sans",sans-serif;letter-spacing:.07em;text-transform:uppercase}
.fb-pill svg{color:#718a4f}
.fb-card h3{position:relative;z-index:1;margin:22px 0 9px;color:#1c1b18;font:500 clamp(23px,2vw,29px)/1.04 "Newsreader",Georgia,serif;letter-spacing:-.045em}
.fb-card p{position:relative;z-index:1;max-width:340px;margin:0;color:#858177;font:400 11px/1.75 "DM Sans",sans-serif}
.fb-card-main h3{max-width:390px;margin-top:24px;font-size:clamp(35px,3.5vw,49px);line-height:.98}
.fb-card-main .fb-main-copy{position:relative;z-index:2;max-width:410px}
.fb-card-main .fb-main-copy p{max-width:315px;font-size:12px}
.fb-card-main .fb-pill{margin-top:22px}
.fb-visual{position:absolute;pointer-events:none;user-select:none}
.fb-chat-window{right:25px;bottom:26px;width:min(48%,370px);min-width:270px;padding:15px;border:1px solid #fff;border-radius:19px;background:#fffefaed;box-shadow:0 24px 55px -32px #39362c70,inset 0 1px 0 #fff;transform:rotate(-2deg)}
.fb-chat-top{display:flex;align-items:center;gap:9px;padding-bottom:12px;border-bottom:1px solid #eeece6}
.fb-chat-avatar{display:grid;place-items:center;width:29px;height:29px;border-radius:50%;background:#e7eadf;color:#687e4d}
.fb-chat-person{display:flex;flex-direction:column;gap:3px}
.fb-chat-person b{color:#34332e;font:600 10px "DM Sans",sans-serif}
.fb-chat-person small{color:#99958c;font:400 8px "DM Sans",sans-serif}
.fb-chat-check{display:grid;place-items:center;margin-left:auto;width:23px;height:23px;border-radius:50%;background:#edf2e4;color:#6e8949}
.fb-chat-body{display:flex;flex-direction:column;gap:9px;padding:14px 2px 2px}
.fb-bubble{max-width:82%;padding:10px 12px;border-radius:12px;color:#666258;font:400 9px/1.5 "DM Sans",sans-serif}
.fb-bubble-left{align-self:flex-start;background:#f1f0eb;border-bottom-left-radius:4px}
.fb-bubble-right{align-self:flex-end;background:#e8eddc;color:#5e7145;border-bottom-right-radius:4px}
.fb-chat-time{align-self:flex-end;color:#aaa69c;font:400 7px "DM Sans",sans-serif}
.fb-profile-art{right:24px;bottom:20px;display:flex;align-items:center;gap:8px;padding:10px 12px;border:1px solid #eeece6;border-radius:14px;background:#fbfaf7;box-shadow:0 12px 25px -20px #3337}
.fb-profile-avatar{display:grid;place-items:center;width:32px;height:32px;border-radius:50%;background:#e8e4d8;color:#77715f}
.fb-profile-lines{display:flex;flex-direction:column;gap:5px;width:70px}
.fb-profile-lines i{display:block;height:5px;border-radius:5px;background:#dedbd2}
.fb-profile-lines i:last-child{width:58%;background:#eae7df}
.fb-toggle-list{display:flex;flex-direction:column;gap:7px;margin-top:17px}
.fb-toggle-row{display:flex;align-items:center;gap:7px;color:#868176;font:400 8px "DM Sans",sans-serif}
.fb-toggle{position:relative;width:25px;height:14px;margin-left:auto;border-radius:20px;background:#dfe8d1}
.fb-toggle:after{content:"";position:absolute;right:2px;top:2px;width:10px;height:10px;border-radius:50%;background:#7b9259}
.fb-file-art{right:23px;bottom:19px;display:flex;align-items:center;gap:10px;min-width:145px;padding:10px 13px;border:1px solid #eeece6;border-radius:13px;background:#fbfaf7}
.fb-file-icon{display:grid;place-items:center;width:31px;height:34px;border-radius:8px;background:#f0e9dc;color:#a47c4e}
.fb-file-label{display:flex;flex-direction:column;gap:4px}
.fb-file-label b{color:#615d54;font:600 8px "DM Sans",sans-serif}
.fb-file-label small{color:#a29e94;font:400 7px "DM Sans",sans-serif}
.fb-file-check{display:grid;place-items:center;width:18px;height:18px;margin-left:auto;border-radius:50%;background:#edf2e4;color:#718a4f}
.fb-card-profile,.fb-card-files{padding-bottom:76px}
.fb-card-people,.fb-card-calm{min-height:210px;padding:25px 28px}
.fb-people-art{position:absolute;right:26px;bottom:25px;display:flex;align-items:center;padding-left:5px}
.fb-person{display:grid;place-items:center;width:34px;height:34px;margin-left:-5px;border:2px solid #fffefa;border-radius:50%;background:#e8e3d7;color:#77705f;font:600 9px "DM Sans",sans-serif}
.fb-person:nth-child(2){background:#dfe8d7}.fb-person:nth-child(3){background:#eadfe8}.fb-person:nth-child(4){background:#e3e7ed}
.fb-person-more{background:#f3f0e8;color:#8a857a}
.fb-people-caption{position:absolute;right:27px;bottom:11px;color:#aaa69d;font:400 7px "DM Sans",sans-serif}
.fb-calm-art{position:absolute;right:26px;bottom:25px;display:flex;align-items:center;gap:4px;height:39px}
.fb-calm-art i{display:block;width:3px;border-radius:5px;background:#b7c49e;animation:fb-wave 1.8s ease-in-out infinite}
.fb-calm-art i:nth-child(1),.fb-calm-art i:nth-child(9){height:9px}
.fb-calm-art i:nth-child(2),.fb-calm-art i:nth-child(8){height:17px;animation-delay:-.3s}
.fb-calm-art i:nth-child(3),.fb-calm-art i:nth-child(7){height:25px;animation-delay:-.6s}
.fb-calm-art i:nth-child(4),.fb-calm-art i:nth-child(6){height:32px;animation-delay:-.9s}
.fb-calm-art i:nth-child(5){height:19px;animation-delay:-1.2s}
.fb-calm-footer{position:absolute;right:24px;bottom:15px;display:flex;align-items:center;gap:6px;color:#a19c91;font:400 8px "DM Sans",sans-serif}
.fb-calm-footer span{width:5px;height:5px;border-radius:50%;background:#a6c66a}
@keyframes fb-wave{0%,100%{transform:scaleY(.7);opacity:.65}50%{transform:scaleY(1);opacity:1}}
@media(max-width:900px){.fb-heading-row{align-items:start;flex-direction:column;gap:18px}.fb-note{max-width:360px}.fb-grid{grid-template-rows:minmax(250px,auto) minmax(250px,auto) minmax(210px,auto)}}
@media(max-width:680px){.fb-section{padding:82px 20px}.fb-heading-row{margin-bottom:34px}.fb-heading h2{font-size:clamp(43px,12vw,57px)}.fb-heading>p:last-child{font-size:12px}.fb-grid{display:flex;flex-direction:column;gap:12px}.fb-card{min-height:215px;padding:23px}.fb-card-main{min-height:470px;padding:25px}.fb-card-main h3{max-width:285px;font-size:39px}.fb-card-main .fb-main-copy p{max-width:270px}.fb-chat-window{right:15px;bottom:18px;width:calc(100% - 48px);min-width:0;max-width:340px}.fb-card-profile,.fb-card-files{min-height:230px}.fb-card-people,.fb-card-calm{min-height:190px}.fb-profile-art,.fb-file-art{right:20px;bottom:16px}.fb-people-art,.fb-calm-art{right:21px;bottom:20px}}
@media(prefers-reduced-motion:reduce){.fb-card,.fb-calm-art i{transition:none;animation:none}}

/* Entrance motion, pointer lighting and tactile card response */
.fb-section:after{content:"";position:absolute;left:-310px;bottom:-430px;width:620px;height:620px;border:1px solid #eae7df;border-radius:50%;pointer-events:none;animation:fb-orbit-drift 26s linear infinite}
.fb-section [data-fb-reveal]{opacity:0;filter:blur(12px);transform:translate3d(0,34px,0) scale(.985);transition:opacity .85s ease,filter .85s ease,transform .95s cubic-bezier(.2,.75,.2,1);transition-delay:var(--fb-delay,0ms);will-change:opacity,transform}
.fb-section [data-fb-reveal].fb-visible{opacity:1;filter:blur(0);transform:translate3d(0,0,0) scale(1)}
.fb-section .fb-card[data-fb-reveal]{transform:perspective(950px) translate3d(0,34px,0) rotateX(2deg) scale(.985);transform-origin:center bottom}
.fb-section .fb-card[data-fb-reveal].fb-visible{transform:perspective(950px) translate3d(0,0,0) rotateX(0) scale(1)}
.fb-section .fb-card[data-fb-reveal].fb-visible:hover{transform:perspective(950px) translate3d(0,-7px,0) rotateX(var(--fb-rx,0deg)) rotateY(var(--fb-ry,0deg)) scale(1.012);border-color:#d9d4c8;box-shadow:0 28px 64px -38px #29271f55,0 0 0 1px #fff inset}
.fb-card:after{content:"";position:absolute;inset:0;z-index:0;pointer-events:none;opacity:0;border-radius:inherit;background:radial-gradient(360px circle at var(--fb-x,50%) var(--fb-y,50%),rgba(255,255,255,.78),transparent 66%);transition:opacity .35s ease}
.fb-card:hover:after{opacity:.9}
.fb-card-main:before{content:"";position:absolute;inset:0;pointer-events:none;opacity:.55;background:radial-gradient(ellipse at 78% 78%,rgba(255,255,255,.9),transparent 48%);animation:fb-breathe 7s ease-in-out infinite}
.fb-chat-window{animation:fb-float 6s ease-in-out infinite}
.fb-chat-avatar{animation:fb-avatar-pulse 3.8s ease-in-out infinite}
.fb-bubble{opacity:0;animation:fb-message-in .65s cubic-bezier(.2,.8,.2,1) forwards}
.fb-bubble-left{animation-delay:.35s}.fb-bubble-right{animation-delay:.95s}
.fb-chat-time{opacity:0;animation:fb-fade-in .5s ease 1.5s forwards}
.fb-profile-art{animation:fb-float 5.8s ease-in-out -1.5s infinite}
.fb-profile-avatar{animation:fb-soft-pulse 3.5s ease-in-out infinite}
.fb-toggle{animation:fb-toggle-glow 2.8s ease-in-out infinite}
.fb-file-art{animation:fb-float 6.2s ease-in-out -2s infinite}
.fb-file-icon{animation:fb-icon-pop 4s ease-in-out infinite}
.fb-people-art .fb-person{animation:fb-person-float 4.2s ease-in-out infinite}
.fb-people-art .fb-person:nth-child(2){animation-delay:-.55s}
.fb-people-art .fb-person:nth-child(3){animation-delay:-1.1s}
.fb-people-art .fb-person:nth-child(4){animation-delay:-1.65s}
.fb-people-art .fb-person:nth-child(5){animation-delay:-2.2s}
.fb-calm-art{filter:drop-shadow(0 0 8px #b7c49e66)}
@keyframes fb-float{0%,100%{translate:0 0}50%{translate:0 -10px}}
@keyframes fb-avatar-pulse{0%,100%{box-shadow:0 0 0 0 #a6c66a00}50%{box-shadow:0 0 0 6px #a6c66a22}}
@keyframes fb-soft-pulse{0%,100%{transform:scale(1)}50%{transform:scale(1.08)}}
@keyframes fb-toggle-glow{0%,100%{box-shadow:0 0 0 0 #a6c66a00}50%{box-shadow:0 0 0 5px #a6c66a22}}
@keyframes fb-icon-pop{0%,100%{transform:translateY(0) rotate(0)}50%{transform:translateY(-4px) rotate(-4deg)}}
@keyframes fb-person-float{0%,100%{transform:translateY(0)}50%{transform:translateY(-5px)}}
@keyframes fb-message-in{from{opacity:0;transform:translateY(9px) scale(.97)}to{opacity:1;transform:translateY(0) scale(1)}}
@keyframes fb-fade-in{to{opacity:1}}
@keyframes fb-breathe{0%,100%{opacity:.35;transform:scale(.98)}50%{opacity:.8;transform:scale(1.04)}}
@keyframes fb-orbit-drift{to{transform:rotate(360deg)}}
@media(max-width:680px){.fb-section .fb-card[data-fb-reveal]{transform:translate3d(0,28px,0) scale(.99)}.fb-section .fb-card[data-fb-reveal].fb-visible{transform:translate3d(0,0,0) scale(1)}.fb-section .fb-card[data-fb-reveal].fb-visible:hover{transform:translateY(-3px) scale(1.005)}}
@media(prefers-reduced-motion:reduce){.fb-section:after,.fb-section:before,.fb-section [data-fb-reveal],.fb-section .fb-card[data-fb-reveal],.fb-card-main:before,.fb-chat-window,.fb-chat-avatar,.fb-bubble,.fb-chat-time,.fb-profile-art,.fb-profile-avatar,.fb-toggle,.fb-file-art,.fb-file-icon,.fb-people-art .fb-person,.fb-calm-art i{animation:none!important;transition:none!important;transform:none!important;filter:none!important;opacity:1!important;translate:none!important}}

`;

export default function FeaturesBento() {
  const sectionRef = useRef<HTMLElement>(null);

  useEffect(() => {
    const section = sectionRef.current;
    if (!section) return;
    const targets = section.querySelectorAll<HTMLElement>("[data-fb-reveal]");
    if (!("IntersectionObserver" in window)) {
      targets.forEach((target) => target.classList.add("fb-visible"));
      return;
    }
    const observer = new IntersectionObserver((entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add("fb-visible");
          observer.unobserve(entry.target);
        }
      });
    }, { threshold: 0.12, rootMargin: "0px 0px -5% 0px" });
    targets.forEach((target) => observer.observe(target));
    return () => observer.disconnect();
  }, []);

  const handleCardPointerMove = (event: ReactPointerEvent<HTMLElement>) => {
    if (event.pointerType === "touch") return;
    const card = event.currentTarget;
    const rect = card.getBoundingClientRect();
    const x = event.clientX - rect.left;
    const y = event.clientY - rect.top;
    const rx = ((y / rect.height) - 0.5) * -3.5;
    const ry = ((x / rect.width) - 0.5) * 3.5;
    card.style.setProperty("--fb-x", `${x}px`);
    card.style.setProperty("--fb-y", `${y}px`);
    card.style.setProperty("--fb-rx", `${rx.toFixed(2)}deg`);
    card.style.setProperty("--fb-ry", `${ry.toFixed(2)}deg`);
  };

  const resetCardPointer = (event: ReactPointerEvent<HTMLElement>) => {
    const card = event.currentTarget;
    card.style.setProperty("--fb-rx", "0deg");
    card.style.setProperty("--fb-ry", "0deg");
  };

  return (
    <>
      <style>{styles}</style>
      <section ref={sectionRef} className="fb-section" id="features" aria-labelledby="fb-title">
        <div className="fb-shell">
          <div className="fb-heading-row">
            <div className="fb-heading" data-fb-reveal style={{ "--fb-delay": "0ms" } as CSSProperties}>
              <p className="fb-eyebrow">What matters to us</p>
              <h2 id="fb-title">A more thoughtful way to stay close.</h2>
              <p>
                6PIN is being shaped around the people you care about, with privacy
                and control considered at every step.
              </p>
            </div>
            <div className="fb-note" data-fb-reveal style={{ "--fb-delay": "130ms" } as CSSProperties}>
              <span className="fb-note-mark"><ShieldCheck size={15} /></span>
              <span>Built around a simple idea: your conversations should feel like yours.</span>
            </div>
          </div>

          <div className="fb-grid">
            <article className="fb-card fb-card-main" data-fb-reveal style={{ "--fb-delay": "180ms" } as CSSProperties} onPointerMove={handleCardPointerMove} onPointerLeave={resetCardPointer}>
              <div className="fb-main-copy">
                <div className="fb-card-meta"><span>01 / The foundation</span><span className="fb-index">6PIN</span></div>
                <span className="fb-pill"><LockKeyhole size={11} /> Privacy at the centre</span>
                <h3>Privacy is a principle, not an afterthought.</h3>
                <p>
                  From your identity to everyday conversations, 6PIN is being
                  designed to put thoughtful privacy choices first.
                </p>
              </div>
              <div className="fb-visual fb-chat-window" aria-hidden="true">
                <div className="fb-chat-top">
                  <span className="fb-chat-avatar"><MessageCircle size={14} /></span>
                  <span className="fb-chat-person"><b>Your conversation</b><small>Just between your people</small></span>
                  <span className="fb-chat-check"><Check size={12} /></span>
                </div>
                <div className="fb-chat-body">
                  <span className="fb-bubble fb-bubble-left">Made it home. Thanks for today.</span>
                  <span className="fb-bubble fb-bubble-right">Glad you did. Talk soon.</span>
                  <span className="fb-chat-time">A little moment, kept simple.</span>
                </div>
              </div>
            </article>

            <article className="fb-card fb-card-profile" data-fb-reveal style={{ "--fb-delay": "300ms" } as CSSProperties} onPointerMove={handleCardPointerMove} onPointerLeave={resetCardPointer}>
              <div className="fb-card-meta"><span>02 / Your identity</span><span className="fb-index">02</span></div>
              <h3>Your profile, your choice.</h3>
              <p>Clearer choices over which personal details you share and who gets to see them.</p>
              <div className="fb-visual fb-profile-art" aria-hidden="true">
                <span className="fb-profile-avatar"><Eye size={15} /></span>
                <span className="fb-profile-lines"><i /><i /></span>
                <span className="fb-toggle" />
              </div>
            </article>

            <article className="fb-card fb-card-files" data-fb-reveal style={{ "--fb-delay": "420ms" } as CSSProperties} onPointerMove={handleCardPointerMove} onPointerLeave={resetCardPointer}>
              <div className="fb-card-meta"><span>03 / Sharing</span><span className="fb-index">03</span></div>
              <h3>Share what matters.</h3>
              <p>Keep photos, documents and everyday moments close to the conversations they belong to.</p>
              <div className="fb-visual fb-file-art" aria-hidden="true">
                <span className="fb-file-icon"><FileText size={16} /></span>
                <span className="fb-file-label"><b>Shared with care</b><small>Photo · Document · More</small></span>
                <span className="fb-file-check"><Check size={11} /></span>
              </div>
            </article>

            <article className="fb-card fb-card-people" data-fb-reveal style={{ "--fb-delay": "540ms" } as CSSProperties} onPointerMove={handleCardPointerMove} onPointerLeave={resetCardPointer}>
              <div className="fb-card-meta"><span>04 / Connection</span><span className="fb-index">04</span></div>
              <h3>Your people, together.</h3>
              <p>One-to-one and group conversations, made to keep connection feeling simple.</p>
              <div className="fb-visual fb-people-art" aria-hidden="true">
                <span className="fb-person">J</span><span className="fb-person">A</span>
                <span className="fb-person">M</span><span className="fb-person">T</span>
                <span className="fb-person fb-person-more"><Users size={12} /></span>
              </div>
              <span className="fb-people-caption" aria-hidden="true">The people who matter</span>
            </article>

            <article className="fb-card fb-card-calm" data-fb-reveal style={{ "--fb-delay": "660ms" } as CSSProperties} onPointerMove={handleCardPointerMove} onPointerLeave={resetCardPointer}>
              <div className="fb-card-meta"><span>05 / The experience</span><span className="fb-index">05</span></div>
              <h3>Less noise. More meaning.</h3>
              <p>A focused messaging experience that puts people ahead of clutter.</p>
              <div className="fb-visual fb-calm-art" aria-hidden="true">
                {Array.from({ length: 9 }, (_, index) => <i key={index} />)}
              </div>
              <span className="fb-calm-footer" aria-hidden="true"><span /> A calmer space to connect</span>
            </article>
          </div>
        </div>
      </section>
    </>
  );
}
