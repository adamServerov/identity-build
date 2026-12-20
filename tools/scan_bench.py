"""Generate fictional pages and time both OCR models. Run from repository root."""
from PIL import Image,ImageDraw,ImageFont,ImageFilter
from pathlib import Path
import subprocess,time,os,sys
out=Path(sys.argv[1]);out.mkdir(exist_ok=True,parents=True)
os.environ['OMP_THREAD_LIMIT']='1'
for i in range(50):
    n=str(2345100+i)
    who=['Петров Иван Сергеевич','Иванова Анна Павловна','Орлов Андрей Ильич','Соколова Ольга Романовна'][i%4]
    issuer=['Северный университет','Восточный институт','Морская академия'][i%3]
    title=['ДИПЛОМ БАКАЛАВРА','ДИПЛОМ МАГИСТРА','ДИПЛОМ СПЕЦИАЛИСТА'][i%3]
    day=f'{i%25+1:02}.06.2024'
    if i<10: rows=[issuer,title,'107724 '+n,'Настоящий диплом свидетельствует о том, что',who,'освоил программу','Дата выдачи '+day]
    elif i<20: rows=[title,'Получатель: '+who,'Серия 107724 Номер '+n,'Кем выдан: '+issuer,'Дата выдачи '+day]
    elif i<25: rows=['DIPLOMA','Awarded to: Alex Turner','Issued by: Ocean College','Number: '+n,'Issue date: '+day]
    else:
        title=['Invoice','Договор аренды','Insurance Policy','Инвойс','Счёт на оплату'][i%5]
        rows=[title+' #'+n,'Invoice date: '+day,'Tax ID 1234567890','Total due: 1240 RUB']
    im=Image.new('RGB',(1400,850),'#faf9f2');d=ImageDraw.Draw(im)
    for j,line in enumerate(rows):
        f=ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVu'+('Serif' if i%2 else 'Sans')+('.ttf'),38+i%6)
        d.text((85,65+j*95),line,font=f,fill='#252327')
    if i%4==2: im=im.filter(ImageFilter.GaussianBlur(1.1))
    im.rotate([0,.6,-1,0][i%4],fillcolor='white').save(out/f'{i}.jpg',quality=72+i%20)
    (out/f'{i}.ref').write_text('\n'.join(rows))
for model in sys.argv[2:]:
    start=time.monotonic()
    for i in range(50):
        subprocess.run(['tesseract',str(out/f'{i}.jpg'),str(out/f'{i}.{Path(model).name}'),'--tessdata-dir',model,'-l','rus+eng'],check=True,stderr=subprocess.DEVNULL)
    print(model,time.monotonic()-start,flush=True)
