"""Validação local para uma base descartável do Café da Amanda. Gera pedidos de teste."""
from urllib.request import Request, urlopen
from urllib.error import HTTPError
import json, sys

def api(path,body=None,method=None,expect=(200,201,204)):
    req=Request("http://127.0.0.1:8082/api/"+path, None if body is None else json.dumps(body).encode(),
                {"Content-Type":"application/json"},method=method)
    try:
        resp=urlopen(req,timeout=12)
    except HTTPError as err:
        resp=err
    raw=resp.read().decode()
    if resp.code not in expect:raise AssertionError((path,resp.code,raw[:400]))
    return json.loads(raw) if raw else None

def check(ok,what):
    if not ok:raise AssertionError(what)
    print("OK",what,flush=True)

def contains(items,n):
    return any(i['numero']==n for i in items)

def history():
    a,b,c=[api('pedidos/'+str(i)) for i in (101,102,103)]
    check((a['taxaEntregaCentavos'],a['totalCentavos'])==(500,3500),'101 mantém entrega de R$ 5 e total de R$ 35')
    check(b['totalCentavos']==1600 and b['situacao']=='RETIRADO','102 retirado por R$ 16')
    check(c['totalCentavos']==3100 and c['situacao']=='PRONTO','103 pronto por R$ 31')
    check(not contains(api('filas/entregas'),103),'103 ausente da fila do Rui')
    api('pedidos/103/situacao',{'para':'SAIU_PARA_ENTREGA'},expect=(400,409,422))
    check(api('pedidos/103')['situacao']=='PRONTO','API bloqueia o despacho do 103')

def test():
    catalogo=api('produtos')
    check(any(p['codigo']=='P05' and not p['disponivel'] for p in catalogo),'Croissant indisponível')
    check([p['codigo'] for p in api('produtos?busca=CAP')]==['P02'],'Busca sem distinguir maiúsculas')
    api('produtos',dict(nome='Amostra',categoria='Teste',preco='0'),expect=(400,422))
    check(True,'Recusa preço zero')
    itens=[dict(produtoCodigo='P02',quantidade=2),dict(produtoCodigo='P03',quantidade=1)]
    base=dict(clienteNome='Teste da oficina',telefone='11900000000',modalidade='RETIRADA',pagamento='PIX',itens=itens,totalCentavos=1,taxaEntregaCentavos=800)
    for produto,q in [('P02',0),('P02',1.5),('P05',1)]:
        api('pedidos',dict(base,itens=[dict(produtoCodigo=produto,quantidade=q)]),expect=(400,409,422))
        check(True,f'Recusa {produto} com quantidade {q}')
    p=api('pedidos',base)
    check((p['subtotalCentavos'],p['taxaEntregaCentavos'],p['totalCentavos'])==(3000,0,3000),'Servidor ignora total adulterado e calcula retirada a R$ 30')
    path='pedidos/'+str(p['numero'])
    def advance(to,expect=(200,)):
        return api(path+'/situacao',dict(para=to),expect=expect)
    api(path+'/confirmar',{})
    check(contains(api('filas/cozinha'),p['numero']),'Retirada confirmada aparece na cozinha')
    advance('RETIRADO',(400,409,422))
    check(api(path)['situacao']=='CONFIRMADO','Não pula etapas')
    cap=next(i for i in catalogo if i['codigo']=='P02')
    def price(value):
        api('produtos/P02',dict(nome=cap['nome'],categoria=cap['categoria'],preco=value,disponivel=True),'PUT')
    check(cap['precoCentavos']==1200,'Preço inicial do cappuccino')
    try:
        price('13,00')
        check(api(path)['totalCentavos']==3000,'Pedido confirmado permanece em R$ 30 com cappuccino a R$ 13')
    finally:
        price('12,00')
    for etapa in ['EM_PREPARO','PRONTO','RETIRADO']:advance(etapa)
    check(api(path)['situacao']=='RETIRADO','Retirada concluída')
    p=api('pedidos',dict(base,modalidade='ENTREGA'))
    path='pedidos/'+str(p['numero'])
    check(p['totalCentavos']==3700,'Rascunho de entrega a R$ 37')
    api(path+'/confirmar',{},expect=(400,422))
    check(api(path)['situacao']=='RASCUNHO','Entrega sem endereço permanece em rascunho')
    api(path+'/cancelar',{'motivo':' '},expect=(400,422))
    api(path+'/cancelar',{'motivo':'Cliente desistiu'})
    check(api(path)['situacao']=='CANCELADO','Cancelamento exige motivo e mantém registro')

if __name__=='__main__':
    if sys.argv[1:]==['--historico']:history()
    elif sys.argv[1:]==['--base-descartavel']:test()
    else:sys.exit('Escolha --historico ou --base-descartavel. Use apenas em ambiente local de teste.')

