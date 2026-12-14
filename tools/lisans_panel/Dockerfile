FROM python:3.12-slim
RUN pip install --no-cache-dir flask==3.0.3 cryptography==43.0.3 gunicorn==23.0.0
WORKDIR /app
COPY lisans_uret.py app.py ./
# gizli klasör sunucuda 10001:10001'e ait (sunucuda böyle bir kullanıcı yok); root olarak çalışmasın
USER 10001:10001
CMD ["gunicorn", "-w", "1", "-b", "0.0.0.0:8000", "--access-logfile", "-", "app:app"]
