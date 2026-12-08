"""
File:        app.py
Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
Course:      CS 499 Computer Science Capstone
             Southern New Hampshire University
Author:      Matthew Randall
Created:     August 2026 (version 1.0, ProjectTwoDashboard.ipynb, CS 340 Project Two)
Modified:    November 25, 2026
Version:     2.0

Description: The Grazioso Salvare search-and-rescue candidate dashboard, rebuilt as a standalone
             Dash application. It filters the Austin Animal Center records by rescue type and
             shows a data table, a breed chart, an outcome summary and a map of the selected
             animal.

Run it from the project folder, with the project's MongoDB server running and set up:

    python app.py

then open http://127.0.0.1:8050 in a browser.

Changes in version 2.0 (CS 499 Enhancement Three)
-------------------------------------------------
  * Runs outside Codio as a normal Python program (Dash) instead of a JupyterDash notebook.
  * Logs in with a read-only account whose password comes from .env, not from the code.
  * The table asks MongoDB for one page of rows at a time. Version 1.0 loaded all 10,000
    records into a pandas DataFrame at startup and sent them all to the browser.
  * Sorting and the column filter boxes run in the database (see table_filter.py).
  * The breed chart and the new outcome summary come from the same aggregation pipeline as the
    table (AnimalShelter.dashboard_page), instead of being counted in Python.
  * If the database is down, or a filter is refused, the dashboard says so in a message bar.
    Version 1.0 showed "0 matching record(s)", which looked like a search with no results.
"""

import logging

import dash_leaflet as dl
import plotly.express as px
from dash import Dash, Input, Output, State, ctx, dash_table, dcc, html

import config
import rescue_queries
import shelter_schema
import table_filter
from CRUD_Python_Module import AnimalShelter, DatabaseUnavailable
from query_validator import QueryRejected

logging.basicConfig(level=logging.INFO,
                    format='%(asctime)s %(levelname)s %(name)s: %(message)s')
logger = logging.getLogger('dashboard')

PAGE_SIZE = 10
BRAND_RED = '#B0143C'
LOGO_FILE = 'Grazioso Salvare Logo.png'


#############################
# Database connection (Model)
#############################

def connect():
    """Connect with the read-only dashboard account and confirm the database answers.

    Returns:
        tuple: (AnimalShelter or None, startup message or None). The dashboard still starts when
            the connection fails, so it can show the problem instead of crashing.
    """
    try:
        account = config.dashboard_account()
        shelter = AnimalShelter(account.username, account.password)
        shelter.check_connection()
        logger.info('Connected to MongoDB as the read-only dashboard account.')
        return shelter, None
    except config.ConfigurationError as error:
        return None, str(error)
    except DatabaseUnavailable as error:
        return None, f'{error} The dashboard will try again on the next search.'


shelter, startup_problem = connect()


def get_shelter():
    """Return the connection, retrying if the server was down when the dashboard started."""
    global shelter
    if shelter is None:
        shelter, problem = connect()
        if shelter is None:
            raise DatabaseUnavailable(problem)
    return shelter


#########################
# Dashboard Layout / View
#########################

def column_definition(name):
    """Table column settings. Numeric columns get numeric filtering and sorting."""
    definition = {'name': name, 'id': name}
    if name in table_filter.NUMERIC_COLUMNS:
        definition['type'] = 'numeric'
        definition['format'] = {'specifier': '.2f'}
    return definition


def message_bar(text, kind='error'):
    """A coloured message strip. kind is 'error' (red) or 'note' (amber)."""
    if not text:
        return None
    colours = {'error': ('#FDECEA', '#8A1C1C'), 'note': ('#FFF6E0', '#7A5300')}
    background, foreground = colours[kind]
    return html.Div(text, role='alert', style={
        'backgroundColor': background, 'color': foreground, 'padding': '10px 16px',
        'borderRadius': '6px', 'margin': '10px 20px', 'fontWeight': 'bold'})


app = Dash(__name__, title='Grazioso Salvare Dashboard')

app.layout = html.Div(style={'fontFamily': 'sans-serif', 'maxWidth': '1400px',
                             'margin': '0 auto'}, children=[
    html.Center([
        # The logo links to the client's home page, as the specification requires. Dash serves
        # files in the assets folder automatically, so the image no longer has to be encoded
        # into the page as base64 the way the notebook did it.
        html.A(html.Img(src=app.get_asset_url(LOGO_FILE), alt='Grazioso Salvare logo',
                        style={'height': '140px'}),
               href='https://www.snhu.edu', target='_blank', rel='noopener noreferrer'),
        html.H1('SNHU CS-340 Dashboard', style={'marginBottom': '4px'}),
        html.H4('Grazioso Salvare Search-and-Rescue Candidate Finder',
                style={'marginTop': '0'}),
        # Unique identifier crediting the developer
        html.B('Developed by Matthew Randall'),
    ]),
    html.Div(id='status-id', children=message_bar(startup_problem)),
    html.Hr(),

    html.Div([
        html.B('Filter by rescue type:'),
        dcc.RadioItems(
            id='filter-type',
            options=[{'label': rescue_queries.RESCUE_LABELS[key], 'value': key}
                     for key in ('water', 'mountain', 'disaster')]
                    + [{'label': 'Reset (all animals)', 'value': 'reset'}],
            value='reset',
            inline=True,
            labelStyle={'marginRight': '25px'},
            inputStyle={'marginRight': '6px'},
        ),
        html.Div(id='filter-summary-id', style={'paddingTop': '8px', 'fontStyle': 'italic'}),
    ], style={'padding': '10px 20px'}),
    html.Hr(),

    dash_table.DataTable(
        id='datatable-id',
        columns=[column_definition(name) for name in shelter_schema.DISPLAY_COLUMNS],
        data=[],
        row_selectable='single',
        selected_rows=[],
        # "custom" means each action is sent to the callback below, which asks MongoDB, instead
        # of being done in the browser on a full copy of the data.
        page_action='custom', page_current=0, page_size=PAGE_SIZE, page_count=1,
        sort_action='custom', sort_mode='multi', sort_by=[],
        filter_action='custom', filter_query='',
        filter_options={'case': 'insensitive'},
        style_table={'overflowX': 'auto'},
        style_cell={'textAlign': 'left', 'minWidth': '110px', 'maxWidth': '220px',
                    'overflow': 'hidden', 'textOverflow': 'ellipsis', 'fontSize': '13px'},
        style_header={'backgroundColor': BRAND_RED, 'color': 'white', 'fontWeight': 'bold'},
        style_data_conditional=[{'if': {'row_index': 'odd'}, 'backgroundColor': '#F5F5F5'}],
    ),
    html.Br(),
    html.Hr(),

    html.Div(style={'display': 'flex', 'flexWrap': 'wrap'}, children=[
        html.Div(id='graph-id', style={'flex': '1 1 420px'}),
        html.Div(id='outcome-id', style={'flex': '1 1 420px'}),
    ]),
    html.Div(id='map-id', style={'padding': '0 20px 30px'}),
])


#############################################
# Interaction Between Components / Controller
#############################################

@app.callback(
    [Output('datatable-id', 'data'),
     Output('datatable-id', 'page_count'),
     Output('datatable-id', 'page_current'),
     Output('datatable-id', 'sort_by'),
     Output('datatable-id', 'filter_query'),
     Output('datatable-id', 'selected_rows'),
     Output('filter-summary-id', 'children'),
     Output('graph-id', 'children'),
     Output('outcome-id', 'children'),
     Output('status-id', 'children')],
    [Input('filter-type', 'value'),
     Input('datatable-id', 'page_current'),
     Input('datatable-id', 'sort_by'),
     Input('datatable-id', 'filter_query')],
    State('datatable-id', 'page_size'))
def update_dashboard(rescue_type, page, sort_by, filter_query, page_size):
    """Query MongoDB for whatever the user just changed and refresh every widget.

    Choosing a rescue type resets the page, the sort and the column filters, so Reset returns
    every widget to its original state, as the specification requires.
    """
    if ctx.triggered_id == 'filter-type':
        page, sort_by, filter_query = 0, [], ''
    page = page or 0
    label = rescue_queries.RESCUE_LABELS.get(rescue_type, '')

    # The radio button value picks one of the fixed rescue filters by name. Anything else is
    # treated as Reset rather than trusted.
    try:
        match = rescue_queries.rescue_filter(rescue_type)
    except KeyError:
        match, label = {}, rescue_queries.RESCUE_LABELS['reset']

    conditions, problems = table_filter.parse_filter_query(filter_query)
    if conditions:
        match = {'$and': ([match] if match else []) + conditions}
    sort = table_filter.parse_sort_by(sort_by)
    note = message_bar(' '.join(problems), 'note') if problems else None

    try:
        result = get_shelter().dashboard_page(match, page=page, page_size=page_size, sort=sort)
    except DatabaseUnavailable as error:
        empty = ([], 1, 0, sort_by, filter_query, [], f'{label}: no data',
                 None, None, message_bar(str(error)))
        return empty
    except QueryRejected as error:
        return ([], 1, 0, sort_by, filter_query, [], f'{label}: no data', None, None,
                message_bar(f'That filter is not allowed: {error}.'))

    total = result['total']
    page_count = max(1, -(-total // page_size))  # ceiling division
    if page >= page_count:
        # A narrower filter can leave the user on a page that no longer exists.
        page = 0
        result = get_shelter().dashboard_page(match, page=0, page_size=page_size, sort=sort)

    rows = result['rows']
    summary = f'{label}: {total:,} matching record(s)'
    return (rows, page_count, page, sort_by, filter_query, [0] if rows else [], summary,
            breed_chart(result), outcome_chart(result), note)


def breed_chart(result):
    """Pie chart of the most common breeds across every matching record, not just this page."""
    if not result['total']:
        return html.Div('No records match the selected filters.', style={'padding': '20px'})
    names = [breed for breed, _ in result['breeds']]
    counts = [count for _, count in result['breeds']]
    if result['other_breeds']:
        names.append('Other breeds')
        counts.append(result['other_breeds'])
    figure = px.pie(names=names, values=counts, title='Breeds in Current Selection')
    figure.update_layout(margin={'t': 60, 'b': 20, 'l': 20, 'r': 20})
    return dcc.Graph(figure=figure)


def outcome_chart(result):
    """Bar chart of how the matching animals left the shelter (adoption, transfer, ...).

    Grazioso Salvare needs dogs that are actually available, so seeing how many candidates were
    adopted or returned to their owners, rather than transferred, helps them judge a rescue
    type's real pool of dogs at a glance.
    """
    if not result['total']:
        return None
    figure = px.bar(x=[name for name, _ in result['outcomes']],
                    y=[count for _, count in result['outcomes']],
                    labels={'x': 'Outcome', 'y': 'Records'},
                    title='Outcomes in Current Selection',
                    color_discrete_sequence=[BRAND_RED])
    figure.update_layout(margin={'t': 60, 'b': 20, 'l': 20, 'r': 20})
    return dcc.Graph(figure=figure)


@app.callback(
    Output('datatable-id', 'style_data_conditional'),
    Input('datatable-id', 'selected_rows'))
def highlight_selected_row(selected_rows):
    """Shade the row whose animal is on the map, keeping the alternating row colours."""
    styles = [{'if': {'row_index': 'odd'}, 'backgroundColor': '#F5F5F5'}]
    for row in selected_rows or []:
        styles.append({'if': {'row_index': row}, 'backgroundColor': '#D2F3FF'})
    return styles


@app.callback(
    Output('map-id', 'children'),
    [Input('datatable-id', 'data'),
     Input('datatable-id', 'selected_rows')])
def update_map(rows, selected_rows):
    """Show the selected animal's location. Columns are looked up by name, not position."""
    if not rows:
        # The breed chart already says when nothing matched, and the message bar explains an
        # outage, so the map area is simply left empty.
        return None
    index = selected_rows[0] if selected_rows else 0
    animal = rows[index] if index < len(rows) else rows[0]
    name = (animal.get('name') or '').strip() or 'Unnamed'

    return dl.Map(style={'width': '100%', 'height': '480px'},
                  center=[animal['location_lat'], animal['location_long']], zoom=11,
                  children=[
                      dl.TileLayer(),
                      dl.Marker(position=[animal['location_lat'], animal['location_long']],
                                children=[
                                    dl.Tooltip(animal.get('breed', '')),
                                    dl.Popup([html.H3('Animal Name'), html.P(name)]),
                                ]),
                  ])


if __name__ == '__main__':
    # 127.0.0.1 keeps the dashboard reachable only from this computer. debug=False because
    # Dash's debug mode allows code to be run from the browser and must never be on outside
    # development.
    app.run(host='127.0.0.1', port=8050, debug=False)
