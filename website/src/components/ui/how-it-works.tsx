import { useState } from "react";
import { ArrowRight, Check, ChevronRight, Fingerprint, LockKeyhole, MessageCircle, Paperclip, Users } from "lucide-react";
import type { LucideIcon } from "lucide-react";

type StepId = "identity" | "people" | "talk" | "share";
const STEPS: Array<{id:StepId;number:string;title:string;description:string;detail:string;icon:LucideIcon}> = [
  {id:"identity",number:"01",title:"Make it yours",description:"Start with an account and shape the profile you want people to see.",detail:"Your profile should introduce you without asking you to reveal everything.",icon:Fingerprint},
  {id:"people",number:"02",title:"Bring your people in",description:"Find familiar faces and build the circles that matter.",detail:"Good communication starts with the right people and intentional groups.",icon:Users},
  {id:"talk",number:"03",title:"Get talking",description:"Move from a first hello to conversations you want to keep.",detail:"A clear, familiar messaging experience lets the conversation take centre stage.",icon:MessageCircle},
  {id:"share",number:"04",title:"Share with intention",description:"Keep files and their context part of the conversation.",detail:"Photos and documents can be personal too. They belong in the privacy story.",icon:Paperclip},
];

const css = \`
.hiw{position:relative;overflow:hidden;padding:clamp(84px,10vw,140px) 24px;background:#f1f0e9;color:#1b1c18;border-top:1px solid #e7e5dc}
.hiw:before,.hiw:after{content:"";position:absolute;width:650px;height:650px;border:1px solid #dfded5;border-radius:50%;pointer-events:none}.hiw:before{right:-370px;top:4%}.hiw:after{left:-420px;bottom:-470px}
.hiw-shell{position:relative;z-index:1;max-width:1180px;margin:auto}
.hiw-head{display:grid;grid-template-columns:1fr minmax(230px,340px);align-items:end;gap:40px;margin-bottom:50px}
.hiw-kicker{display:flex;align-items:center;gap:10px;color:#858477;font:600 10px "DM Sans",sans-serif;letter-spacing:.17em;text-transform:uppercase}.hiw-kicker:before{content:"";width:7px;height:7px;border-radius:50%;background:#a6c66a;box-shadow:0 0 0 4px #e4ebd7}
.hiw-head h2{margin:19px 0 0;font:500 clamp(47px,6vw,75px)/.92 "Newsreader",Georgia,serif;letter-spacing:-.065em}.hiw-head h2 em{color:#788667;font-weight:400}
.hiw-intro{margin:0 0 5px;color:#858277;font:400 12px/1.85 "DM Sans",sans-serif}
.hiw-grid{display:grid;grid-template-columns:minmax(290px,.78fr) minmax(0,1.22fr);gap:clamp(30px,6vw,78px);align-items:center}
.hiw-steps{position:relative;display:flex;flex-direction:column}.hiw-steps:before{content:"";position:absolute;left:20px;top:28px;bottom:28px;width:1px;background:linear-gradient(#c6c9b8,#d9d8ce)}
.hiw-step{position:relative;display:grid;grid-template-columns:42px minmax(0,1fr) 18px;align-items:start;gap:14px;width:100%;padding:18px 8px 19px 0;border:0;border-bottom:1px solid #deddd4;background:transparent;color:inherit;text-align:left;cursor:pointer;transition:transform .25s}.hiw-step:last-child{border-bottom:0}.hiw-step:hover{transform:translateX(4px)}
.hiw-num{position:relative;z-index:1;display:grid;place-items:center;width:41px;height:41px;border:1px solid #d4d4ca;border-radius:50%;background:#f1f0e9;color:#88877d;font:600 9px "DM Sans",sans-serif;transition:.3s}
.hiw-step[aria-pressed=true] .hiw-num{border-color:#83956b;background:#273127;color:#e9f0df;box-shadow:0 0 0 5px #dfe5d3}
.hiw-step-copy{display:flex;flex-direction:column;gap:6px}.hiw-step-copy strong{color:#34352f;font:600 14px "DM Sans",sans-serif}.hiw-step[aria-pressed=true] strong{color:#263526}.hiw-step-copy small{max-width:320px;color:#858479;font:400 10px/1.65 "DM Sans",sans-serif}
.hiw-step-arrow{margin-top:12px;color:#61774d;opacity:0;transform:translateX(-4px);transition:.25s}.hiw-step[aria-pressed=true] .hiw-step-arrow{opacity:1;transform:none}
.hiw-foot{display:flex;align-items:center;gap:9px;margin-top:20px;color:#8d8b80;font:500 9px "DM Sans",sans-serif}.hiw-foot svg{color:#7a8c60}
.hiw-preview{position:relative;min-height:535px;overflow:hidden;border:1px solid #e2e0d6;border-radius:28px;background:radial-gradient(ellipse at center,#f9f8f2 0,#eeede4 68%,#e8e7de 100%);box-shadow:0 32px 75px -58px #34342a88,inset 0 1px #fff}
.hiw-preview:before{content:"";position:absolute;inset:0;opacity:.4;background-image:radial-gradient(#8e927e2d .7px,transparent .7px);background-size:18px 18px;mask-image:radial-gradient(ellipse at center,#000,transparent 78%)}
.hiw-top{position:absolute;z-index:3;left:20px;right:20px;top:18px;display:flex;justify-content:space-between;align-items:center;color:#96958a;font:600 8px "DM Sans",sans-serif;letter-spacing:.14em;text-transform:uppercase}
.hiw-brand{display:flex;align-items:center;gap:8px}.hiw-brand i{display:grid;place-items:center;width:22px;height:22px;border-radius:7px;background:#253028;color:#edf1e6;font-style:normal}
.hiw-status{display:flex;align-items:center;gap:7px;padding:7px 9px;border:1px solid #e1e2d8;border-radius:20px;background:#fbfaf5;letter-spacing:.08em}.hiw-status i{width:5px;height:5px;border-radius:50%;background:#8da56d;box-shadow:0 0 7px #8da56d}
.hiw-stage{position:relative;z-index:1;display:grid;place-items:center;min-height:535px;padding:65px 22px 54px;animation:hiw-in .5s both}
.hiw-orbit{position:absolute;width:390px;height:390px;border:1px solid #d9dbce;border-radius:50%;animation:hiw-spin 38s linear infinite}.hiw-orbit:before,.hiw-orbit:after{content:"";position:absolute;width:7px;height:7px;border-radius:50%;background:#a6c66a;box-shadow:0 0 12px #a6c66a88}.hiw-orbit:before{top:15%;left:20%}.hiw-orbit:after{right:8%;bottom:22%;width:5px;height:5px;background:#9aa9a0}.hiw-orbit.two{width:290px;height:290px;border-style:dashed;animation-direction:reverse;animation-duration:55s}
.hiw-phone{position:relative;z-index:2;width:min(100%,310px);min-height:385px;padding:13px;border:1px solid #d7d8ce;border-radius:27px;background:#fffefa;box-shadow:0 30px 60px -36px #343a2e88,inset 0 1px #fff;transform:rotate(-1deg);animation:hiw-float 6s ease-in-out infinite}
.hiw-phone-top{display:flex;justify-content:space-between;padding:4px 4px 12px;border-bottom:1px solid #eeede7;color:#858579;font:600 8px "DM Sans",sans-serif;letter-spacing:.1em;text-transform:uppercase}.hiw-phone-top b{color:#34372f}
.hiw-phone-body{padding:18px 6px 4px}.hiw-phone-label{color:#96968b;font:600 7px "DM Sans",sans-serif;letter-spacing:.13em;text-transform:uppercase}.hiw-phone-title{margin:9px 0 12px;color:#292c26;font:500 27px/.99 "Newsreader",Georgia,serif;letter-spacing:-.045em}.hiw-phone-sub{margin:0 0 16px;color:#909085;font:400 8px/1.7 "DM Sans",sans-serif}
.hiw-profile{display:flex;align-items:center;gap:11px;padding:12px;border:1px solid #e9e8df;border-radius:14px;background:#f7f7f1}.hiw-avatar{display:grid;place-items:center;flex:none;width:39px;height:39px;border-radius:50%;background:#dfe7d5;color:#586b47;font:600 11px "DM Sans",sans-serif}.hiw-lines{display:flex;flex:1;flex-direction:column;gap:6px}.hiw-lines b{color:#44463e;font:600 9px "DM Sans",sans-serif}.hiw-lines i{display:block;width:72%;height:5px;border-radius:5px;background:#dedfd4}
.hiw-pills{display:flex;flex-direction:column;gap:8px;margin-top:12px}.hiw-pill{display:flex;align-items:center;gap:8px;padding:9px 10px;border:1px solid #eeede6;border-radius:10px;color:#77786d;font:500 8px "DM Sans",sans-serif}.hiw-pill svg{color:#82976a}.hiw-pill span{margin-left:auto;color:#9b9b90;font-size:7px}
.hiw-people{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin-top:10px}.hiw-person{display:flex;align-items:center;gap:7px;padding:9px 7px;border:1px solid #edede5;border-radius:11px;background:#fbfaf6}.hiw-person .hiw-avatar{width:28px;height:28px;font-size:7px}.hiw-person b{color:#56574e;font:600 7px "DM Sans",sans-serif}.hiw-person small{display:block;margin-top:3px;color:#a09f94;font:400 6px "DM Sans",sans-serif}
.hiw-chat{display:flex;flex-direction:column;gap:9px;margin-top:10px}.hiw-bubble{max-width:85%;padding:10px 12px;border-radius:12px;background:#f0f0e9;color:#67685f;font:400 8px/1.55 "DM Sans",sans-serif;animation:hiw-in .5s both}.hiw-bubble.right{align-self:flex-end;background:#e6edda;color:#60734d;animation-delay:.15s}.hiw-chat-meta{align-self:flex-end;color:#a1a197;font:400 6px "DM Sans",sans-serif}
.hiw-file{display:flex;align-items:center;gap:10px;margin-top:10px;padding:12px;border:1px solid #e8e8df;border-radius:13px;background:#f9f9f3}.hiw-file-icon{display:grid;place-items:center;width:35px;height:39px;border-radius:9px;background:#eee9df;color:#a17f50}.hiw-file-copy{display:flex;flex:1;flex-direction:column;gap:5px}.hiw-file-copy b{color:#55564d;font:600 8px "DM Sans",sans-serif}.hiw-file-copy small{color:#a09f93;font:400 7px "DM Sans",sans-serif}
.hiw-caption{position:absolute;z-index:3;left:20px;right:20px;bottom:17px;display:flex;justify-content:space-between;gap:10px;color:#96958a;font:500 7px "DM Sans",sans-serif;letter-spacing:.08em}.hiw-caption b{color:#73796b}
@keyframes hiw-in{from{opacity:0;transform:translateY(10px)}to{opacity:1;transform:translateY(0)}}@keyframes hiw-spin{to{transform:rotate(360deg)}}@keyframes hiw-float{0%,100%{translate:0 0}50%{translate:0 -7px}}
@media(max-width:900px){.hiw-head{grid-template-columns:1fr;gap:18px}.hiw-intro{max-width:580px}.hiw-grid{grid-template-columns:1fr;gap:25px}.hiw-steps{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:0 18px}.hiw-steps:before{display:none}.hiw-step{border-top:1px solid #deddd4;border-bottom:0;padding:16px 8px 16px 0}.hiw-step:nth-child(-n+2){border-top:0}}
@media(max-width:600px){.hiw{padding:80px 17px}.hiw-head{margin-bottom:32px}.hiw-head h2{font-size:clamp(43px,12vw,58px)}.hiw-intro{font-size:11px}.hiw-steps{grid-template-columns:1fr}.hiw-step{padding:12px 3px;border-top:1px solid #deddd4}.hiw-step:first-child{border-top:0}.hiw-steps:before{display:block;left:18px;top:20px;bottom:20px}.hiw-preview,.hiw-stage{min-height:490px}.hiw-stage{padding:65px 12px 54px}.hiw-top{left:13px;right:13px;top:13px}.hiw-caption{left:13px;right:13px;bottom:12px}.hiw-phone{width:min(100%,285px);min-height:370px}.hiw-orbit{width:320px;height:320px}.hiw-orbit.two{width:245px;height:245px}}
@media(prefers-reduced-motion:reduce){.hiw-orbit,.hiw-phone,.hiw-stage,.hiw-bubble{animation:none!important;transition:none!important}}
\`;

export default function HowItWorks(){
  const [selected,setSelected]=useState<StepId>("identity");
  const active=STEPS.find(step=>step.id===selected)??STEPS[0];
  return <><style>{css}</style><section className="hiw" id="how-it-works" aria-labelledby="hiw-title">
    <div className="hiw-shell">
      <header className="hiw-head"><div><div className="hiw-kicker">The 6PIN journey</div><h2 id="hiw-title">A few simple steps.<br/><em>A more thoughtful way to connect.</em></h2></div><p className="hiw-intro">Getting closer should feel natural. 6PIN is being shaped around a clear journey: set up your identity, connect with your people, talk and share with intention.</p></header>
      <div className="hiw-grid">
        <div><div className="hiw-steps" role="group" aria-label="Explore the 6PIN journey">{STEPS.map(step=><button key={step.id} type="button" className="hiw-step" aria-pressed={selected===step.id} onClick={()=>setSelected(step.id)}><span className="hiw-num">{step.number}</span><span className="hiw-step-copy"><strong>{step.title}</strong><small>{step.description}</small></span><ChevronRight className="hiw-step-arrow" size={16}/></button>)}</div><div className="hiw-foot"><LockKeyhole size={13}/> Privacy is a principle at every step.</div></div>
        <div className="hiw-preview">
          <div className="hiw-top"><span className="hiw-brand"><i>6</i> 6PIN / PRODUCT JOURNEY</span><span className="hiw-status"><i/> Interactive walkthrough</span></div>
          <div className="hiw-stage" key={active.id} aria-live="polite"><div className="hiw-orbit"/><div className="hiw-orbit two"/>
            <div className="hiw-phone"><div className="hiw-phone-top"><b>6PIN</b><span>{active.number} / 04</span></div><div className="hiw-phone-body"><div className="hiw-phone-label">{active.title}</div>
              {selected==="identity"&&<><h3 className="hiw-phone-title">Start with what feels right.</h3><p className="hiw-phone-sub">A profile that introduces you on your terms.</p><div className="hiw-profile"><span className="hiw-avatar">JD</span><span className="hiw-lines"><b>Your profile</b><i/><i/></span></div><div className="hiw-pills"><div className="hiw-pill"><Check size={12}/> Profile details <span>Review</span></div><div className="hiw-pill"><Check size={12}/> Visibility choices <span>Set up</span></div></div></>}
              {selected==="people"&&<><h3 className="hiw-phone-title">Your world, your circle.</h3><p className="hiw-phone-sub">A preview of the people-first experience.</p><div className="hiw-people">{[["AM","Alex Morgan"],["SK","Sam Kim"],["RJ","Riley James"],["TA","Taylor A."]].map(([initials,name])=><div className="hiw-person" key={initials}><span className="hiw-avatar">{initials}</span><span><b>{name}</b><small>Your contact</small></span></div>)}</div><div className="hiw-pill" style={{marginTop:11}}><Users size={12}/> Your trusted circle <span>Explore</span></div></>}
              {selected==="talk"&&<><h3 className="hiw-phone-title">Pick up where it matters.</h3><p className="hiw-phone-sub">A conversation preview, without the clutter.</p><div className="hiw-chat"><div className="hiw-bubble">Hey, are we still on for this weekend?</div><div className="hiw-bubble right">Absolutely. Looking forward to it.</div><div className="hiw-chat-meta">Example conversation · Just now</div><div className="hiw-pill"><MessageCircle size={12}/> One-to-one or group chats <span>Explore</span></div></div></>}
              {selected==="share"&&<><h3 className="hiw-phone-title">Keep the context close.</h3><p className="hiw-phone-sub">Files belong with the people and conversation they are for.</p><div className="hiw-file"><span className="hiw-file-icon"><Paperclip size={17}/></span><span className="hiw-file-copy"><b>Weekend-plan.pdf</b><small>Example attachment · PDF</small></span><Check size={14}/></div><div className="hiw-pill" style={{marginTop:13}}><LockKeyhole size={12}/> Thoughtful file protection <span>Our goal</span></div></>}
            </div></div>
          </div>
          <div className="hiw-caption"><span>{active.detail}</span><b>{active.number} / 04</b></div>
        </div>
      </div>
    </div>
  </section></>;
}
