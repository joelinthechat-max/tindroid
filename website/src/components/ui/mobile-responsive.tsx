const css = `
/* Responsive foundation: the page must never create a horizontal page scroll. */
img,video{max-width:100%;height:auto}
main{min-width:0;overflow-x:clip}
main>section{scroll-margin-top:16px}
button,a{-webkit-tap-highlight-color:transparent}
.oh-mobile-nav{display:none}

@media(max-width:900px){
  .fb-section,.pv-section,.hiw,.exp,.sec,.pc-section,.faq,.brand-story{scroll-margin-top:12px}
  .exp-stage,.exp-window,.exp-content,.exp-panel,.sec-detail,.pc-panel{min-width:0}
  .brand-story-shell,.footer-shell,.fb-shell,.pv-shell,.hiw-shell,.exp-shell,.sec-shell,.pc-shell,.faq-shell{width:100%;min-width:0}
}

@media(max-width:700px){
  main{overflow-x:hidden}
  /* Replace the scaled desktop navigation with a readable, touch-friendly mobile bar. */
  .oh{height:calc(981px * var(--oh-s,.37) + 64px)!important;min-height:460px!important}
  .oh .oh-stage{left:50%!important;top:54px!important;transform:scale(var(--oh-s,.37)) translateX(-50%)!important;transform-origin:0 0!important}
  .oh-mobile-nav{position:absolute;z-index:60;top:12px;left:17px;right:17px;display:flex;align-items:center;justify-content:space-between;gap:12px;height:36px}
  .oh-mobile-brand{display:flex;align-items:center;justify-content:center;width:112px;height:34px;padding:5px 8px;border-radius:8px;background:#07152b}
  .oh-mobile-brand img{display:block;width:100%;height:auto}
  .oh-mobile-links{display:flex;align-items:center;gap:7px}
  .oh-mobile-links a{display:flex;align-items:center;justify-content:center;min-height:36px;padding:0 12px;border:1px solid #e9e7e1;border-radius:22px;background:#fffefa;color:#272722;font:600 10px/1 "DM Sans",sans-serif}
  .oh .logo,.oh .menu,.oh .app{display:none!important}
  .oh .cardL,.oh .cardR,.oh .badge,.oh .trusted,.oh .avs,.oh .tl-line,.oh .br-line,.oh .calm,.oh .br-star,.oh .lines{display:none!important}

  .fb-section{padding:76px 18px}
  .fb-heading h2,.pv-heading h2,.hiw-head h2,.exp-head h2,.sec-head h2,.pc-head h2,.faq-head h2,.brand-story-head h2{max-width:100%;overflow-wrap:anywhere}
  .pv-section,.sec,.pc-section{padding-top:76px;padding-bottom:76px}
  .hiw{padding:76px 17px}
  .exp{padding:76px 14px}
  .faq{padding:76px 18px}
  .brand-story{padding:76px 18px}

  /* Controls and preview tabs should be comfortable to tap. */
  .pv-selector,.pc-item,.sec-choice,.hiw-step,.faq-question,.exp-tab{min-height:44px}
  .pv-node{min-height:40px}
  .exp-tabs{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:7px;margin-top:15px}
  .exp-tab{min-width:0;justify-content:center;gap:7px;padding:9px 8px;font-size:9px}
  .exp-stage{min-width:0;width:100%;overflow:hidden}
  .exp-window{min-width:0;width:100%}
  .exp-content{min-width:0}
  .exp-panel{min-width:0;width:100%}
  .exp-person-copy,.exp-file-copy,.hiw-step-copy,.sec-choice-copy,.pc-item-copy{min-width:0}
  .sec-list{grid-template-columns:1fr}
  .sec-choice{grid-template-columns:34px minmax(0,1fr) 16px}
  .sec-choice-copy strong{font-size:10px}
  .sec-choice-copy small{font-size:8px;line-height:1.45}
  .sec-number{font-size:8px}
  .sec-node{font-size:7px}

  /* Increase text in the miniature app previews: illustrative UI, not footnotes. */
  .exp-person-copy b{font-size:9px}
  .exp-person-copy small{font-size:8px}
  .exp-list-title{font-size:11px}
  .exp-msg{font-size:9px;line-height:1.55}
  .exp-msg-meta,.exp-day{font-size:8px}
  .exp-group b{font-size:9px}
  .exp-group small,.exp-file-copy small{font-size:8px}
  .exp-file-copy b{font-size:9px}
  .exp-pref{font-size:9px}
  .hiw-phone-label{font-size:8px}
  .hiw-phone-sub{font-size:9px}
  .hiw-pill{font-size:9px}
  .hiw-pill span{font-size:8px}
  .hiw-phone-top,.hiw-top{font-size:8px}
  .hiw-person b{font-size:8px}
  .hiw-person small{font-size:7px}
  .pc-node{font-size:8px}
  .pc-note{font-size:9px;line-height:1.5}
  .pc-disclosure{font-size:9px;line-height:1.65}
  .pc-bottomline{font-size:8px}
  .pv-node-label b{font-size:9px}
  .pv-node-label small{font-size:7px}
  .pv-status{font-size:7px}
  .pv-detail p{font-size:10px;line-height:1.7}
  .sec-copy p{font-size:10px;line-height:1.7}
  .sec-tech li{font-size:8px}
  .sec-disclosure{font-size:9px;line-height:1.65}
  .sec-footline{font-size:7px}
  .faq-question strong{font-size:12px}
  .faq-answer p{font-size:11px;line-height:1.7}
  .brand-discipline p{font-size:11px}
  .brand-lead-name p,.jet-parent-copy p{font-size:11px;line-height:1.7}

  .cta{padding:74px 18px}
  .cta h2{font-size:clamp(42px,11.5vw,58px);line-height:.96}
  .cta-copy{font-size:11px;line-height:1.75}
  .cta-note{font-size:9px;line-height:1.6;align-items:flex-start}
  .cta-actions{gap:9px}
  .cta-button{min-height:46px;font-size:11px}
  .brand-reveal{padding:12px}
  .brand-reveal-frame{border-radius:12px}
  .site-footer{padding:34px 18px 22px}
  .footer-top{grid-template-columns:repeat(2,minmax(0,1fr));gap:24px 16px}
  .footer-brand-block{grid-column:1/-1}
  .footer-brand-copy{font-size:11px;line-height:1.7}
  .footer-col h3{font-size:9px}
  .footer-col a{font-size:11px;line-height:1.4}
  .footer-bottom{align-items:flex-start;flex-direction:column;gap:12px;font-size:9px;line-height:1.5}
}

@media(max-width:420px){
  .oh-mobile-nav{left:13px;right:13px}
  .oh-mobile-brand{width:102px}
  .oh-mobile-links a{padding:0 10px;font-size:9px}
  .oh .oh-stage{top:50px!important}
  .fb-section{padding-left:16px;padding-right:16px}
  .fb-card{padding:20px}
  .fb-card-main{min-height:450px}
  .pv-section,.sec,.pc-section,.faq,.brand-story{padding-left:15px;padding-right:15px}
  .pv-selector{padding:9px 8px}
  .pv-selector-copy b{font-size:9px}
  .pv-selector-copy small{font-size:7px}
  .pv-visual{min-height:440px}
  .pv-orbit-one{width:225px;height:225px}
  .pv-orbit-two{width:300px;height:300px}
  .pv-orbit-three{width:370px;height:370px}
  .pv-node-identity{left:1%}
  .pv-node-conversations{right:1%}
  .pv-node-files{left:1%}
  .pv-node-devices{right:1%}
  .sec-detail{padding:17px 12px}
  .sec-node.a,.sec-node.c{left:-3px}
  .sec-node.b,.sec-node.d{right:-3px}
  .sec-copy h3{font-size:27px}
  .sec-tech{gap:5px}
  .sec-tech li{font-size:7px;padding:6px}
  .exp-stage{grid-template-columns:42px minmax(0,1fr);min-height:520px}
  .exp-rail{padding:12px 3px}
  .exp-rail-btn{width:34px;height:38px}
  .exp-window{padding:8px 5px}
  .exp-list-items{grid-template-columns:1fr 1fr}
  .exp-person{min-width:0}
  .exp-person-copy b{font-size:8px}
  .exp-person-copy small{font-size:7px}
  .exp-panel{padding:10px 8px}
  .exp-tab{font-size:8px}
  .hiw-preview,.hiw-stage{min-height:465px}
  .hiw-phone{width:min(100%,270px);padding:11px}
  .hiw-orbit{width:285px;height:285px}
  .hiw-orbit.two{width:225px;height:225px}
  .faq-question{grid-template-columns:23px minmax(0,1fr) 18px;gap:7px}
  .brand-lead-card{min-height:300px;padding:22px}
  .jet-wordmark{font-size:68px}
  .footer-top{gap:22px 12px}
  .footer-brand img{width:132px}
  .footer-col{gap:10px}
}


/* Readability pass: mobile text should be comfortably readable without zooming. */
@media(max-width:700px){
  .oh{height:calc(981px * var(--oh-s,.42) + 68px)!important;min-height:490px!important}
  .oh .oh-stage{transform:scale(var(--oh-s,.42)) translateX(-50%)!important}
  .oh-mobile-nav{height:42px}
  .oh-mobile-brand{height:39px;width:120px}
  .oh-mobile-links a{min-height:42px;padding:0 14px;font-size:12px}

  .fb-heading h2,.pv-heading h2,.hiw-head h2,.exp-head h2,.sec-head h2,.pc-head h2,.faq-head h2,.brand-story-head h2{
    font-size:clamp(36px,9.5vw,48px)!important;line-height:1.04!important;letter-spacing:-.045em
  }
  .fb-heading>p:last-child,.pv-heading>p:last-child,.hiw-intro,.exp-head p,.sec-intro,.pc-intro,.faq-intro,.brand-story-head>p{
    font-size:16px!important;line-height:1.7!important
  }
  .fb-eyebrow,.pv-kicker,.hiw-kicker,.exp-kicker,.sec-kicker,.pc-kicker,.faq-kicker,.brand-story-kicker{
    font-size:12px!important;letter-spacing:.12em
  }
  .fb-card-main h3{font-size:clamp(30px,8vw,38px)!important;line-height:1.05}
  .fb-card h3{font-size:24px!important;line-height:1.12}
  .fb-card p,.fb-main-copy p{font-size:15px!important;line-height:1.65!important}
  .fb-file-label b,.fb-profile-label b{font-size:13px!important}
  .fb-file-label small{font-size:11px!important}

  .pv-selector-copy b{font-size:14px!important}
  .pv-selector-copy small{font-size:12px!important;line-height:1.45}
  .pv-selector-number{font-size:11px!important}
  .pv-detail-label{font-size:12px!important}
  .pv-detail h3{font-size:27px!important}
  .pv-detail p{font-size:15px!important;line-height:1.7!important}
  .pv-node-label b{font-size:11px!important}
  .pv-node-label small{font-size:10px!important}
  .pv-status{font-size:10px!important;line-height:1.4}

  .hiw-step{padding:14px 5px!important;min-height:58px}
  .hiw-step-copy strong{font-size:15px!important}
  .hiw-step-copy small{font-size:13px!important;line-height:1.5!important}
  .hiw-num{font-size:12px!important}
  .hiw-foot{font-size:13px!important}
  .hiw-phone-label,.hiw-phone-top,.hiw-top{font-size:11px!important}
  .hiw-phone-title{font-size:21px!important;line-height:1.15}
  .hiw-phone-sub{font-size:13px!important;line-height:1.5!important}
  .hiw-pill{font-size:12px!important;line-height:1.35}
  .hiw-pill span{font-size:11px!important}
  .hiw-person b{font-size:11px!important}
  .hiw-person small{font-size:10px!important}

  .exp-tab{font-size:12px!important;min-height:44px}
  .exp-brand,.exp-list-title{font-size:12px!important}
  .exp-person-copy b,.exp-group b,.exp-file-copy b{font-size:11px!important}
  .exp-person-copy small,.exp-group small,.exp-file-copy small{font-size:10px!important;line-height:1.4}
  .exp-msg{font-size:11px!important;line-height:1.5!important}
  .exp-msg-meta,.exp-day,.exp-time{font-size:10px!important}
  .exp-pref{font-size:12px!important}
  .exp-note,.exp-state{font-size:12px!important;line-height:1.55!important}

  .sec-choice-copy strong{font-size:14px!important;line-height:1.25}
  .sec-choice-copy small{font-size:12px!important;line-height:1.4}
  .sec-number,.sec-node{font-size:10px!important}
  .sec-principle{font-size:13px!important;line-height:1.55}
  .sec-copy h3{font-size:clamp(26px,7vw,32px)!important}
  .sec-copy p{font-size:15px!important;line-height:1.7!important}
  .sec-tech li{font-size:11px!important}
  .sec-disclosure{font-size:12px!important;line-height:1.65!important}
  .sec-footline{font-size:10px!important}

  .pc-item-copy strong{font-size:14px!important}
  .pc-item-copy small{font-size:12px!important;line-height:1.45}
  .pc-node{font-size:10px!important}
  .pc-copy h3{font-size:clamp(26px,7vw,32px)!important}
  .pc-copy p{font-size:15px!important;line-height:1.7!important}
  .pc-note{font-size:12px!important;line-height:1.5}
  .pc-disclosure{font-size:12px!important;line-height:1.65!important}
  .pc-bottomline{font-size:10px!important}

  .faq-question strong{font-size:15px!important;line-height:1.4}
  .faq-answer p{font-size:15px!important;line-height:1.7!important}
  .faq-bottom{font-size:12px!important;line-height:1.5}
  .faq-aside p{font-size:14px!important;line-height:1.6}

  .brand-discipline h3{font-size:16px!important}
  .brand-discipline p,.brand-lead-name p,.jet-parent-copy p{font-size:15px!important;line-height:1.7!important}
  .brand-lead-name h3,.jet-parent-copy h3{font-size:20px!important}
  .jet-label{font-size:12px!important}

  .cta h2{font-size:clamp(38px,10vw,52px)!important;line-height:1.02!important}
  .cta-copy{font-size:16px!important;line-height:1.7!important}
  .cta-note{font-size:13px!important;line-height:1.6!important}
  .cta-button{min-height:50px!important;padding:0 18px!important;font-size:14px!important}
  .footer-brand-copy{font-size:14px!important;line-height:1.65!important}
  .footer-col h3{font-size:12px!important}
  .footer-col a{font-size:14px!important;line-height:1.5!important}
  .footer-bottom{font-size:12px!important;line-height:1.6!important}
}
@media(max-width:420px){
  .oh{height:calc(981px * var(--oh-s,.42) + 68px)!important;min-height:490px!important}
  .oh-mobile-links a{font-size:11px!important}
  .fb-card{padding:19px}
  .exp-tab{font-size:11px!important;padding:8px 6px}
}

@media(prefers-reduced-motion:reduce){
  .oh .orb,.oh-mobile-links a,.exp-tab,.brand-reveal img{animation:none!important;transition:none!important}
}
`;

export default function MobileResponsive(){
  return <style>{css}</style>;
}
