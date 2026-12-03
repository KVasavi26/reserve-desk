import {Component,OnInit,OnDestroy} from '@angular/core';
import {CommonModule} from '@angular/common';
import {FormsModule} from '@angular/forms';
import {bootstrapApplication} from '@angular/platform-browser';

type Stock={sku:string,available:number};
type Order={id:string,sku:string,qty:number,status:string,attempts:number};
@Component({selector:'app-root',standalone:true,imports:[CommonModule,FormsModule],template:`
<main><header><h1>Reserve Desk</h1><p>Inventory and order reservations</p></header>
<p role="status">{{message}}</p>
<section><form #f="ngForm" (ngSubmit)="send('stock')" ><h2>Receive stock</h2>
<label>SKU<input required pattern="[A-Za-z0-9_-]{1,32}" name="sku" [(ngModel)]="stockSku"></label>
<label>Units<input type="number" required min="1" max="100000" name="qty" [(ngModel)]="stockQty"></label>
<button [disabled]="busy||f.invalid">Add units</button></form>
<form #o="ngForm" (ngSubmit)="send('orders')"><h2>Reserve units</h2>
<label>SKU<select required name="sku" [(ngModel)]="orderSku"><option *ngFor="let s of stock" [value]="s.sku">{{s.sku}} · {{s.available}} available</option></select></label>
<label>Units<input type="number" required min="1" max="100000" name="qty" [(ngModel)]="orderQty"></label>
<button [disabled]="busy||o.invalid">Place order</button></form></section>
<h2>Orders</h2><p *ngIf="!orders.length">No orders yet.</p>
<article *ngFor="let r of orders"><strong>{{r.sku}} × {{r.qty}}</strong><span>{{r.status}}</span><small>{{r.id}} · {{r.attempts}} delivery attempts</small></article></main>`,
styles:[`main{max-width:850px;margin:auto;padding:32px 20px;color:#193642;font:16px/1.5 system-ui}h1{font:3rem Georgia,serif;margin:0}section{display:grid;grid-template-columns:1fr 1fr;gap:16px}form,article{background:white;padding:18px;border:1px solid #cedce0;border-radius:10px;margin:10px 0}label,small{display:block}input,select,button{display:block;font:inherit;padding:8px;margin:4px 0 12px;max-width:100%;box-sizing:border-box}button{background:#245464;color:white;border:0;border-radius:4px;cursor:pointer}button:disabled{opacity:.55}article span{float:right;color:#35624b}small{overflow-wrap:anywhere}@media(max-width:600px){section{grid-template-columns:1fr}}`]})
class App implements OnInit,OnDestroy{
  stock:Stock[]=[];orders:Order[]=[];stockSku='';orderSku='';stockQty=1;orderQty=1;message='';busy=false;
  timer?:number;refreshing=false;pendingKey='';fingerprint='';
  ngOnInit(){this.refresh();this.timer=window.setInterval(()=>this.refresh(),2500);}
  ngOnDestroy(){clearInterval(this.timer);}
  async refresh(){
    if(this.refreshing)return;this.refreshing=true;
    try{
      const [stock,orders]=await Promise.allSettled(['/api/stock','/api/orders'].map(async url=>{
        const response=await fetch(url);if(!response.ok)throw Error();return response.json();
      }));
      if(stock.status==='fulfilled'){this.stock=stock.value;if(!this.orderSku)this.orderSku=this.stock[0]?.sku||'';}
      if(orders.status==='fulfilled')this.orders=orders.value;
      if(stock.status==='rejected'||orders.status==='rejected')this.message='A service is offline. Displaying the last available data.';
    }finally{this.refreshing=false;}
  }
  async send(path:string){
    if(this.busy)return;this.busy=true;
    const order=path==='orders';
    const body=new URLSearchParams({sku:order?this.orderSku:this.stockSku,qty:String(order?this.orderQty:this.stockQty)});
    if(order){
      if(!this.pendingKey||this.fingerprint!==body.toString()){this.pendingKey=crypto.randomUUID();this.fingerprint=body.toString();}
      body.set('id',this.pendingKey);
    }
    try{
      const res=await fetch('/api/'+path,{method:'POST',body});
      if(!res.ok)throw Error('Request failed ('+res.status+'). Check the service and inputs.');
      if(order)this.pendingKey='';
      this.message=order?'Order recorded. Waiting for inventory confirmation.':'Stock received.';
      await this.refresh();
    }catch(e){this.message=String(e);}
    finally{this.busy=false;}
  }
}
bootstrapApplication(App);
