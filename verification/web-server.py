"""Loopback HTTP test peers. Requires aioquic and h2."""
import asyncio, ssl
from aioquic.asyncio import QuicConnectionProtocol, serve
from aioquic.h3.connection import H3Connection
from aioquic.h3.events import HeadersReceived
from aioquic.quic.configuration import QuicConfiguration
from h2.connection import H2Connection
from h2.config import H2Configuration
from h2.events import RequestReceived
class Server(QuicConnectionProtocol):
    def __init__(self,*args,**kwargs):
        super().__init__(*args,**kwargs)
        self.h=H3Connection(self._quic)
    def quic_event_received(self,e):
        for item in self.h.handle_event(e):
            if isinstance(item,HeadersReceived):
                self.h.send_headers(item.stream_id,[(b':status',b'200'),(b'content-length',b'6')])
                self.h.send_data(item.stream_id,b'hello3',end_stream=True)
                self.transmit()
async def one(r,w):
    await r.readuntil(b'\r\n\r\n')
    w.write(b'HTTP/1.1 200 OK\r\nContent-Length: 6\r\nConnection: close\r\n\r\nhello1')
    await w.drain()
    w.close()
async def two(r,w):
    h=H2Connection(config=H2Configuration(client_side=False))
    h.initiate_connection()
    w.write(h.data_to_send())
    while data:=await r.read(65536):
        for item in h.receive_data(data):
            if isinstance(item,RequestReceived):
                h.send_headers(item.stream_id,[(':status','200'),('content-length','6')])
                h.send_data(item.stream_id,b'hello2',end_stream=True)
        w.write(h.data_to_send())
        await w.drain()
from aioquic.quic.events import StreamDataReceived
class Echo(QuicConnectionProtocol):
    def quic_event_received(self,e):
        if isinstance(e,StreamDataReceived):
            self._quic.send_stream_data(e.stream_id,e.data,end_stream=e.end_stream)
            self.transmit()
async def main():
    echo=QuicConfiguration(is_client=False,alpn_protocols=['echo'])
    echo.load_cert_chain('cert.pem','key.pem')
    eq=await serve('127.0.0.1',17444,configuration=echo,create_protocol=Echo)
    c=QuicConfiguration(is_client=False,alpn_protocols=['h3'])
    c.load_cert_chain('cert.pem','key.pem')
    q=await serve('127.0.0.1',17443,configuration=c,create_protocol=Server)
    ctx=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    ctx.load_cert_chain('cert.pem','key.pem')
    ctx.set_alpn_protocols(['h2'])
    b=await asyncio.start_server(two,'127.0.0.1',17442,ssl=ctx)
    a=await asyncio.start_server(one,'127.0.0.1',17441)
    await a.serve_forever()
asyncio.run(main())
