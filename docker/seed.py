"""Données d'exemple, créées par la Gateway comme le ferait le front : chaque écriture passe donc par les règles de rôles.
docker compose --profile demo run --rm demo        Relancer est sans danger : rien n'est refait si le premier chantier existe.
Les dates partent d'aujourd'hui : les tableaux de bord ont toujours des retards et des alertes à montrer."""
import datetime as dt, json, os, sys, time, urllib.error, urllib.request

GATEWAY, PASSWORD = os.environ['GATEWAY'], os.environ['DEMO_PASSWORD']
COMPANY = 'c0000000-0000-0000-0000-000000000001'


def http(method, path, body=None, token=None):
    headers = {'Content-Type': 'application/json'} | ({'Authorization': 'Bearer ' + token} if token else {})
    req = urllib.request.Request(GATEWAY + path, method=method, headers=headers, data=None if body is None else json.dumps(body).encode())
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            raw = r.read()
            return r.status, json.loads(raw) if raw else None
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8', 'replace')[:300]
    except OSError as e:   # la Gateway n'écoute pas encore
        return 0, str(e)


def login(email):
    return http('POST', '/auth/login', {'email': email, 'password': PASSWORD})


def wait(what, ready, seconds=240):
    end = time.time() + seconds
    while time.time() < end:
        if ready(): return
        time.sleep(3)
    sys.exit(f'{what} : pas de réponse après {seconds} s (docker compose ps, docker compose logs)')


wait('connexion', lambda: login('admin@buildwise.tn')[0] == 200)
admin = login('admin@buildwise.tn')[1]['accessToken']
# un compte par rôle dans la première entreprise ; l'administrateur et le chef de projet viennent du realm
for email, name, role in [('chantier@buildwise.tn', 'Karim Chantier', 'SITE_MANAGER'), ('achats@buildwise.tn', 'Nadia Achats', 'PURCHASING_MANAGER'),
                          ('direction@buildwise.tn', 'Leila Direction', 'EXECUTIVE')]:
    s, d = http('POST', '/registrations', {'email': email, 'fullName': name, 'password': PASSWORD, 'role': role, 'companyId': COMPANY}, admin)
    if s not in (200, 201, 409): sys.exit(f'inscription de {email} -> {s} {d}')   # 409 : existe déjà
TOKENS = {role: login(email)[1]['accessToken'] for role, email in
          [('PM', 'chef.projet@buildwise.tn'), ('SITE', 'chantier@buildwise.tn'), ('ACHATS', 'achats@buildwise.tn')]}
for path in ('/projects', '/workers', '/materials', '/budget-lines', '/reviews'):
    wait(path, lambda: http('GET', path, token=TOKENS['PM'])[0] == 200)


def role_for(path):
    """Le rôle qui a le droit d'écrire là (voir security/RoleRules de chaque service)."""
    if path.startswith(('/timesheets', '/reviews', '/material-shortages')): return 'SITE'
    return 'ACHATS' if path.startswith('/material') else 'PM'


def write(method, path, body):
    s, d = http(method, path, body, TOKENS[role_for(path)])
    if s not in (200, 201, 204): sys.exit(f'{method} {path} -> {s} {d}')
    return d
def post(path, body): return write('POST', path, body)
def put(path, body): return write('PUT', path, body)
def get(path): return http('GET', path, token=TOKENS['PM'])[1]


today = dt.date.today()
D = lambda n: (today + dt.timedelta(days=n)).isoformat()
T = lambda n: dt.datetime.combine(today + dt.timedelta(days=n), dt.time(12)).isoformat() + 'Z'
# les cinq critères d'un avis (qualité, délais, sécurité, autonomie, propreté) pour une note donnée
SHAPES = {5: [(5, 5, 4, 5, 5), (5, 4, 5, 5, 5), (5, 5, 5, 4, 5)], 4: [(4, 5, 3, 4, 4), (5, 3, 4, 4, 4), (4, 4, 5, 3, 4)],
          3: [(3, 2, 4, 3, 3), (4, 3, 3, 2, 3), (3, 3, 2, 4, 3)], 2: [(2, 1, 3, 2, 2), (3, 2, 2, 1, 2)], 1: [(1, 1, 2, 1, 1)]}

if any(p['name'] == 'Tour Lac 2' for p in get('/projects')):
    print('déjà rempli')
    sys.exit()

# ---- planning : chantiers, phases, tâches ----
later = []
def project(name, address, start, end, status, phases):
    p = post('/projects', {'companyId': COMPANY, 'name': name, 'address': address, 'startDate': D(start), 'endDate': D(end), 'status': status})
    out = {'id': p['id'], 'tasks': {}}
    for i, (ph, tasks) in enumerate(phases):
        phase = post(f"/projects/{p['id']}/phases", {'name': ph, 'position': i + 1})
        for name_, due, skill, progress, status_ in tasks:
            task = post('/tasks', {'phaseId': phase['id'], 'name': name_, 'plannedEnd': D(due), 'requiredSkill': skill})
            if progress or status_ != 'TODO':   # à la fin : une tâche terminée refuse affectations et heures
                later.append((task['id'], {'name': name_, 'plannedEnd': D(due), 'requiredSkill': skill, 'progress': progress, 'status': status_}))
            out['tasks'][name_] = task['id']
    return out

lac = project('Tour Lac 2', 'Rue du Lac Biwa, Les Berges du Lac, Tunis', -330, 300, 'IN_PROGRESS', [
    ('Fondations', [('Étanchéité des fondations', -32, 'LABORER', 100, 'DONE')]),
    ('Structure', [('Ferraillage, niveau 5', -3, 'MASON', 100, 'DONE'), ('Coulage béton, niveau 5', 6, 'MASON', 67, 'IN_PROGRESS'), ('Montage de la grue n° 2', 11, 'CRANE_OPERATOR', 0, 'TODO')]),
])
oliv = project('Résidence Les Oliviers', 'Route de Tunis km 4, Sfax', -280, 140, 'IN_PROGRESS', [
    ('Gros œuvre', [('Élévation des murs, bloc B', -60, 'MASON', 100, 'DONE')]),
    ('Second œuvre', [('Réseau électrique, étages 1 à 3', -4, 'ELECTRICIAN', 40, 'IN_PROGRESS'), ('Aménagement intérieur, bloc B', 10, 'CARPENTER', 55, 'IN_PROGRESS'),
                      ('Plomberie sanitaires, bloc A', -18, 'PLUMBER', 100, 'DONE'), ('Carrelage, étages 1 et 2', 8, 'MASON', 25, 'IN_PROGRESS')]),
    ('Finitions', [('Finitions extérieures', 28, 'PAINTER', 0, 'TODO')]),
])
zarzis = project('Entrepôt Zarzis', 'Zone industrielle, Zarzis', -190, 80, 'IN_PROGRESS', [
    ('Charpente', [('Pose de la charpente métallique', 4, 'WELDER', 30, 'BLOCKED')]),
    ('Dallage', [('Dallage industriel', 31, 'MASON', 0, 'TODO')]),
])
ennasr = project('École Ennasr', 'Cité Ennasr 2, Ariana', 45, 350, 'PLANNED', [('Terrassement', [('Terrassement général', 75, 'CRANE_OPERATOR', 0, 'TODO')])])

# ---- workforce : ouvriers, affectations, pointages ----
def worker(name, rate, skills):
    return post('/workers', {'companyId': COMPANY, 'fullName': name, 'hourlyRate': rate, 'skills': skills})['id']
W = {n: worker(n, r, s) for n, r, s in [
    ('Amine Gharbi', 14, ['MASON']), ('Walid Ferchichi', 12, ['MASON', 'LABORER']), ('Sami Ayari', 18, ['ELECTRICIAN']), ('Fathi Mansour', 17, ['WELDER']),
    ('Nizar Belhadj', 15, ['CARPENTER']), ('Hamza Riahi', 11, ['PAINTER']), ('Bilel Saidi', 20, ['CRANE_OPERATOR']), ('Slim Bouazizi', 16, ['PLUMBER']), ('Tarek Hmidi', 10, ['LABORER']),
]}
task = {**lac['tasks'], **oliv['tasks'], **zarzis['tasks']}
for w, tk, a, b in [
    ('Amine Gharbi', 'Coulage béton, niveau 5', -1, 6), ('Walid Ferchichi', 'Coulage béton, niveau 5', -1, 6), ('Amine Gharbi', 'Ferraillage, niveau 5', -13, -3),
    ('Sami Ayari', 'Réseau électrique, étages 1 à 3', -22, -4), ('Nizar Belhadj', 'Aménagement intérieur, bloc B', -14, 10), ('Fathi Mansour', 'Pose de la charpente métallique', -8, 4),
    ('Slim Bouazizi', 'Carrelage, étages 1 et 2', -6, 8), ('Walid Ferchichi', 'Carrelage, étages 1 et 2', 0, 8), ('Slim Bouazizi', 'Plomberie sanitaires, bloc A', -49, -18),
    ('Tarek Hmidi', 'Étanchéité des fondations', -64, -32), ('Hamza Riahi', 'Finitions extérieures', 13, 28),
]:
    post('/assignments', {'workerId': W[w], 'taskId': task[tk], 'from': D(a), 'to': D(b)})

# ---- lignes de budget d'abord : le coût d'un pointage se range dans la ligne LABOR ----
lines = {}
for pid, rows in [(lac['id'], [('LABOR', 1_900_000), ('MATERIALS', 2_600_000), ('EQUIPMENT', 700_000), ('SUBCONTRACTING', 450_000)]),
                  (oliv['id'], [('LABOR', 820_000), ('MATERIALS', 1_200_000), ('EQUIPMENT', 380_000)]),
                  (zarzis['id'], [('LABOR', 500_000), ('MATERIALS', 600_000)])]:
    for cat, amount in rows:
        lines[(pid, cat)] = post('/budget-lines', {'projectId': pid, 'category': cat, 'amount': amount})['id']

for w, tk, hours in [('Amine Gharbi', 'Coulage béton, niveau 5', [9, 8]), ('Walid Ferchichi', 'Coulage béton, niveau 5', [8, 8]), ('Sami Ayari', 'Réseau électrique, étages 1 à 3', [8, 10, 9, 8, 6]),
                     ('Nizar Belhadj', 'Aménagement intérieur, bloc B', [7.5, 8, 8, 8, 4, 8]), ('Fathi Mansour', 'Pose de la charpente métallique', [4, 8, 8]), ('Slim Bouazizi', 'Carrelage, étages 1 et 2', [8, 8, 8])]:
    day = 0
    for h in hours:
        while (today + dt.timedelta(days=day)).weekday() == 6: day -= 1   # pas le dimanche
        post('/timesheets', {'workerId': W[w], 'taskId': task[tk], 'date': D(day), 'hours': h})
        day -= 1

for tid, body in later:
    put(f'/tasks/{tid}', body)

# ---- evaluation ----
author = http('GET', '/me', token=TOKENS['SITE'])[1]['id']
for w, tk, pid, score, comment in [
    ('Tarek Hmidi', 'Étanchéité des fondations', lac['id'], 4, 'Travail propre, réception sans réserve.'), ('Amine Gharbi', 'Ferraillage, niveau 5', lac['id'], 5, 'En avance sur le planning.'),
    ('Slim Bouazizi', 'Plomberie sanitaires, bloc A', oliv['id'], 5, 'Essais de pression réussis du premier coup.'), ('Sami Ayari', 'Réseau électrique, étages 1 à 3', oliv['id'], 3, 'Retard sur le tirage des câbles.'),
    ('Nizar Belhadj', 'Aménagement intérieur, bloc B', oliv['id'], 5, 'Menuiseries posées sans reprise.'), ('Amine Gharbi', 'Coulage béton, niveau 5', lac['id'], 4, 'Bonne coordination avec le coffrage.'),
    ('Walid Ferchichi', 'Coulage béton, niveau 5', lac['id'], 4, 'Sérieux, quelques retards le matin.'), ('Fathi Mansour', 'Pose de la charpente métallique', zarzis['id'], 4, 'Soudures soignées.'),
]:
    review = post('/reviews', {'workerId': W[w], 'taskId': task[tk], 'projectId': pid, 'score': score, 'comment': comment, 'authorId': author})
    put(f"/reviews/{review['id']}/criteria", {'marks': SHAPES[score][len(tk) % len(SHAPES[score])]})

# ---- materials : catalogue (3 créés par le service), stocks, ruptures, commandes ----
mats = {m['name']: m['id'] for m in get('/materials')}
for name, unit, price, cat in [('Sable 0/4', 'm³', 42, 'granulat'), ('Brique 12 trous', 'palette', 310, 'maçonnerie'), ('Carrelage grès 60×60', 'm²', 36, 'revêtement'), ('Bois de coffrage', 'm³', 820, 'bois')]:
    mats[name] = post('/materials', {'name': name, 'unit': unit, 'unitPrice': price, 'category': cat, 'specs': {}})['id']
names = list(mats)
cement, steel = names[0], names[1]
stock = {}
for m, pid, qty, thr in [(cement, lac['id'], 140, 200), (steel, zarzis['id'], 0.8, 3), ('Sable 0/4', lac['id'], 65, 40), ('Brique 12 trous', oliv['id'], 22, 10),
                         (cement, oliv['id'], 260, 150), ('Bois de coffrage', lac['id'], 4, 6), ('Carrelage grès 60×60', oliv['id'], 420, 100)]:
    stock[(m, pid)] = post(f'/materials/{mats[m]}/site-stocks', {'projectId': pid, 'quantity': qty, 'threshold': thr})['id']
post('/material-shortages', {'siteStockId': stock[(steel, zarzis['id'])], 'missingQty': 2.5})
post('/material-shortages', {'siteStockId': stock[(cement, lac['id'])], 'missingQty': 80})
orders = [post('/material-orders', {'projectId': pid, 'materialId': mats[m], 'quantity': q}) for m, pid, q in
          [(steel, zarzis['id'], 3), (cement, lac['id'], 300), ('Carrelage grès 60×60', oliv['id'], 420), ('Bois de coffrage', lac['id'], 6), ('Brique 12 trous', oliv['id'], 12)]]
for o, status in zip(orders[2:], ['DELIVERED', 'DELIVERED', 'CANCELLED']):
    put(f"/material-orders/{o['id']}", {'projectId': o['projectId'], 'materialId': o['materialId'], 'quantity': o['quantity'], 'status': status})

# ---- budget : dépenses saisies à la main sur six mois ----
for (pid, cat), months in [((lac['id'], 'LABOR'), [150, 170, 180, 190, 200, 210]), ((lac['id'], 'MATERIALS'), [260, 240, 300, 280, 250, 300]), ((lac['id'], 'EQUIPMENT'), [40, 55, 60, 60, 55, 60]),
                           ((oliv['id'], 'LABOR'), [80, 90, 100, 110, 110, 120]), ((oliv['id'], 'MATERIALS'), [120, 130, 160, 150, 150, 160]), ((oliv['id'], 'EQUIPMENT'), [15, 20, 20, 20, 15, 20]),
                           ((zarzis['id'], 'LABOR'), [20, 30, 40, 40, 35, 35]), ((zarzis['id'], 'MATERIALS'), [50, 80, 90, 80, 70, 70])]:
    for i, k in enumerate(months):
        post(f'/budget-lines/{lines[(pid, cat)]}/costs', {'source': 'MANUAL', 'amount': k * 1000, 'occurredAt': T(-(5 - i) * 30 - 3)})
# tout relire une fois : un coût arrivé avant sa ligne de budget n'est pas gardé par la recherche
post('/search/reindex', {})
print('rempli :', len(task) + len(ennasr['tasks']), 'tâches,', len(W), 'ouvriers,', len(mats), 'matériaux')
