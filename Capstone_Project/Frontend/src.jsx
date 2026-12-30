import React,{useEffect,useState} from 'react'
import {createRoot} from 'react-dom/client'
import './style.css'

const categories=['Rice','Wheat','Vegetables','Fruits','Pulses','Other']
const icons=['🍚','🌾','🥕','🍎','🫘','🌱']
const money=n=>'₹'+Number(n).toLocaleString('en-IN',{maximumFractionDigits:2})
const sum=(rows,fn)=>rows.reduce((a,r)=>a+fn(r),0)
const next={PAID:'PACKED',PACKED:'SHIPPED',SHIPPED:'DELIVERED'}
const go=page=>location.hash=page
function Form({submit,children,label}){
  return <form onSubmit={e=>{
    e.preventDefault()
    const el=e.currentTarget
    submit(Object.fromEntries(new FormData(el)),el)
  }}>{children}<button>{label}</button></form>
}
function field(name,label,type='text',value='',extra={}){
  return <label>{label}<input required name={name} type={type} defaultValue={value} {...extra}/></label>
}
function listing(p={}){
  return <>
    {field('title','Product','text',p.title,{maxLength:100})}
    <label>Category<select name="category" defaultValue={p.category}>{categories.map(c=><option key={c}>{c}</option>)}</select></label>
    {field('price','₹ per kg','number',p.price,{min:.01,step:.01})}
    {!p.id && field('stock','Available kg','number','',{min:0,max:1000000})}
  </>
}
function App(){
  const [user,setUser]=useState(JSON.parse(sessionStorage.user||'null'))
  const [page,setPage]=useState(location.hash.slice(1)||'Market')
  const [data,setData]=useState({products:[],orders:[],mine:[],notifications:[],farmers:[]})
  const [error,setError]=useState('')
  const [busy,setBusy]=useState(false)
  const [filters,filter]=useState({q:'',category:'',location:'',max:''})
  const [cart,put]=useState([])
  const farmer=user?.kind==='FARMER'
  const {products,mine,orders,notifications,farmers}=data
  const farm=farmers[0]||{}
  const paid=orders.filter(o=>!['PENDING','CANCELLED'].includes(o.stage))
  const pages=farmer?['Dashboard','Farm','Orders','Updates']:['Market','Cart',...(user?['Orders','Updates']:[])]
  async function api(path,body,method='GET'){
    const response=await fetch('/api/'+path,{method,headers:{'Content-Type':'application/json',...(user?{Authorization:'Bearer '+user.token}:{})},body:JSON.stringify(body)})
    const result=await response.json().catch(()=>null)
    if(!response.ok) throw Error(result?.message||({401:'Sign in again to continue.',403:'Check your login or permission for this action.',400:'Check the form values.'}[response.status]||'Service unavailable. Please refresh.'))
    return result
  }
  const [version,reload]=useState(0)
  useEffect(()=>{
    const route=()=>{setPage(location.hash.slice(1)||'Market');setError('')}
    window.addEventListener('hashchange',route)
    return ()=>window.removeEventListener('hashchange',route)
  },[])
  useEffect(()=>{
    let live=true
    const paths=farmer?['orders','notifications','farmers','products/mine']:['products',...(user?['orders','notifications']:[])]
    const query=new URLSearchParams(Object.entries(filters).filter(([,v])=>v))
    Promise.all(paths.map(async path=>[path.split('/').pop(),await api(path+(path==='products'?'?'+query:''))]))
      .then(entries=>{if(live)setData(old=>({...old,...Object.fromEntries(entries)}))})
      .catch(e=>{if(live)setError(e.message)})
    return ()=>{live=false}
  },[user,page,version,filters])
  async function act(path,body,method='POST',done){
    if(busy)return
    setBusy(true);setError('')
    try{const result=await api(path,body,method);done?.(result);reload(v=>v+1)}
    catch(e){setError(e.message)}
    finally{setBusy(false)}
  }
  const login=page==='Login'
  const auth=!user&&(login||page==='Register')
  const update=(key,value)=>filter({...filters,[key]:value})
  return <>
    <header><nav><a className="brand" href={farmer?'#Dashboard':'#Market'}>❧ Fieldcart</a>
    {pages.map(p=><a className={page===p?'active':''} key={p} href={'#'+p}>{p}{p==='Cart'?' ('+cart.length+')':''}</a>)}
    {user?<button onClick={()=>{sessionStorage.removeItem('user');location.replace(location.pathname);location.reload()}}>Sign out</button>:<><a href="#Login">Log in</a><button onClick={()=>go('Register')}>Join free</button></>}
    </nav></header>
    <main>
    {error&&<aside role="alert">{error}</aside>}
    {user&&<div className="row"><small>{user.kind} · {user.name}</small><button className="light" onClick={()=>{setError('');reload(v=>v+1)}}>↻ Refresh</button></div>}
    <fieldset disabled={busy}>
    {auth?<article className="auth" key={page}><small>FIELDCART ACCOUNT</small><h1>{login?'Welcome back':'Join the market'}</h1>
      <Form label={login?'Log in':'Create account'} submit={d=>act('auth/'+page.toLowerCase(),d,'POST',u=>{
        sessionStorage.user=JSON.stringify(u);setUser(u);go(u.kind==='FARMER'?(login?'Dashboard':'Farm'):cart.length?'Cart':'Market')
      })}>
      {!login&&<>{field('name','Full name')}<label>Account type<select name="kind">{['CUSTOMER','FARMER','RETAILER','WHOLESALER'].map(r=><option key={r}>{r}</option>)}</select></label></>}
      {field('email','Email','email')}{field('password','Password','password','',{minLength:8,maxLength:64,placeholder:'At least 8 characters'})}
      </Form><a href={login?'#Register':'#Login'}>{login?'Create an account':'Already registered? Log in'}</a></article>
    :farmer&&page==='Farm'?<>
      <h1>My farm</h1><article><Form key={JSON.stringify(farm)} label="Save profile" submit={d=>act('farmers',d,'PUT')}>
      {field('farm','Farm name','text',farm.farm)}{field('location','Location','text',farm.location)}</Form></article>
      {farm.farm&&<><h2>List a harvest</h2><article><Form label="Add listing" submit={(d,el)=>act('products',d,'POST',()=>el.reset())}>{listing()}</Form></article></>}
      <h2>Inventory</h2>{mine.map(p=><article key={JSON.stringify(p)}><Form label="Save details" submit={d=>act('products/'+p.id,d,'PUT')}>{listing(p)}</Form>
      <Form label="Update stock" submit={d=>act('inventory/'+p.id,{...d,previous:p.stock},'PUT')}>{field('stock','Available kg','number',p.stock,{min:0})}</Form></article>)}</>
    :user&&page==='Updates'?<><h1>Order updates</h1>{!notifications.length&&'No updates yet.'}{notifications.map(n=><article key={n.id}>{n.title} · #{n.reference_id.slice(0,8)} · {n.message} · {new Date(n.created).toLocaleString()}</article>)}</>
    :user&&page==='Orders'?<><h1>{farmer?'Incoming orders':'My orders'}</h1>
    {!orders.length&&'No orders yet.'}{orders.map(o=><article key={o.id}>
    <div className="row"><small>#{o.id.slice(0,8)} · {new Date(o.created).toLocaleDateString()}</small><strong>{o.stage}</strong></div>
    <h2>{o.title} · {o.kg} kg · {money(o.total)}</h2><p>Delivery to {o.address}</p>
    {farmer&&next[o.stage]&&<button onClick={()=>act('orders/'+o.id+'/'+next[o.stage])}>Mark {next[o.stage].toLowerCase()}</button>}
    {!farmer&&o.stage==='PENDING'&&<><button onClick={()=>act('payments/'+o.id)}>Pay {money(o.total)} (simulation)</button> <button className="light" onClick={()=>act('orders/'+o.id+'/CANCELLED')}>Cancel order</button></>}</article>)}</>
    :farmer?<><h1>Sales dashboard</h1><div className="grid">{[['Paid sales',money(sum(paid,o=>o.total))],['Sold',sum(paid,o=>o.kg)+' kg'],['Paid orders',paid.length]].map(([k,v])=><article key={k}>{k}<h2>{v}</h2></article>)}</div>
      <h2>Sales by product</h2>{!mine.length&&<a href="#Farm">Set up your farm and add a product →</a>}
      {mine.map(p=>{const rows=paid.filter(o=>o.product===p.id);return <article className="row" key={p.id}><b>{p.title}</b><span>{sum(rows,o=>o.kg)} kg sold · {p.stock} kg left</span><strong>{money(sum(rows,o=>o.total))}</strong></article>})}</>
    :page==='Cart'?<><h1>Your cart</h1>{!cart.length?<a href="#Market">Browse the market →</a>:<>
      {cart.map(p=><article className="row" key={p.id}><b>{p.title} · {p.kg} kg</b>{money(p.price*p.kg)}<button className="light" onClick={()=>put(cart.filter(x=>x.id!==p.id))}>Remove</button></article>)}
      <h2>Total {money(sum(cart,p=>p.kg*p.price))}</h2>
      <p>Each listing becomes a separate order. Pay individually under Orders.</p>
      {user?<Form label="Place orders" submit={d=>act('orders',{...d,items:cart.map(({id,kg,price})=>({id,kg,price}))},'POST',()=>{put([]);go('Orders')})}>{field('address','Delivery address','text','',{maxLength:240})}</Form>:<a href="#Login">Log in to order →</a>}</>}</>
    :<>
      <section><small>THE FARMERS’ MARKET</small><h1>Fresh from the field.</h1><p>Buy directly from growers, by the kilogram.</p>
      <input type="search" placeholder="Search rice, wheat, vegetables…" aria-label="Search produce" value={filters.q} onChange={e=>update('q',e.target.value)}/></section>
      <div className="row chips">{['',...categories].map(c=><button className={filters.category===c?'':'light'} key={c} onClick={()=>update('category',c)}>{c||'All produce'}</button>)}</div>
      <div className="row"><h2>Available harvests</h2><input placeholder="Farm location" aria-label="Location" value={filters.location} onChange={e=>update('location',e.target.value)}/><input type="number" min="0" placeholder="Max ₹ / kg" aria-label="Maximum price" value={filters.max} onChange={e=>update('max',e.target.value)}/></div>
      <div className="grid">{products.map(p=><article key={p.id}><div className="crop">{icons[categories.indexOf(p.category)]}</div><small>{p.category} · {p.stock} kg left</small><h2>{p.title}</h2><p>{p.farm} · {p.location}</p><strong>{money(p.price)} / kg</strong>
      {p.stock>0&&<Form label={cart.some(x=>x.id===p.id)?'Update cart':'Add to cart'} submit={d=>{put([...cart.filter(x=>x.id!==p.id),{...p,kg:Number(d.kg)}]);go('Cart')}}>{field('kg','Quantity (kg)','number',1,{min:1,max:p.stock})}</Form>}</article>)}</div>
      {!products.length&&!error&&<article>No listings match yet. {user?'Try another filter.':<a href="#Register">Register as a farmer to list your harvest →</a>}</article>}</>}
    </fieldset></main></>
}
createRoot(document.getElementById('root')).render(<App/>)
